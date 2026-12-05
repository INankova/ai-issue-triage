package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.llm.LlmRequest;
import io.github.inankova.triage.replies.KnowledgeSource;
import io.github.inankova.triage.similarity.EmbeddingText;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * One version of the reply judge's prompt (ROADMAP P7.4), built like the reply prompt it judges. The instructions come
 * from {@code prompts/reply-judge/<version>.st} and go into the system message; the issue, the sources, the draft and
 * the real answer go into the user message inside delimiters. A released version is never edited (CLAUDE.md).
 */
final class ReplyJudgePrompt {

    /** Model calls that judge replies are logged under this purpose, apart from the drafts ({@code reply}). */
    static final String PURPOSE = "reply-judge";

    /** Each source's answer is cut like in the reply prompt, so the judge sees what the drafting model saw. */
    static final int MAX_ANSWER_CHARS = 800;

    /** The real answer is cut longer: it is what the draft is compared with. */
    static final int MAX_REAL_ANSWER_CHARS = 1_500;

    /**
     * The answer's shape, sent as structured output (P3.6). The rationale comes first, so the model writes its
     * comparison before it decides the scores.
     */
    static final String OUTPUT_SCHEMA = """
            {
              "type": "object",
              "properties": {
                "rationale": {"type": "string"},
                "grounded": {"type": "boolean"},
                "correct": {"type": "boolean"},
                "appropriate": {"type": "boolean"}
              },
              "required": ["rationale", "grounded", "correct", "appropriate"]
            }""";

    /** The start of one of our own tags, such as {@code </reply>} or {@code <source}, written inside the text. */
    private static final Pattern DELIMITER_TAG =
            Pattern.compile("<(?=/?(?:issue|source|title|answer|reply|real_answer)\\b)", Pattern.CASE_INSENSITIVE);

    private final String version;

    private final String instructions;

    private ReplyJudgePrompt(String version, String instructions) {
        this.version = version;
        this.instructions = instructions;
    }

    /** Loads a version, such as {@code v1}, from the classpath. */
    static ReplyJudgePrompt load(String version) {
        String path = "prompts/reply-judge/" + version + ".st";
        try (InputStream in = ReplyJudgePrompt.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalArgumentException("No such prompt: " + path);
            }
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
            return new ReplyJudgePrompt(version, text.strip());
        } catch (IOException e) {
            throw new UncheckedIOException("Can't read " + path, e);
        }
    }

    String version() {
        return version;
    }

    /** The request for one draft, to the configured model; {@link ReplyJudge} may pick another. */
    LlmRequest request(ReplyToJudge reply) {
        String issue = "<issue number=\"" + reply.number() + "\">\n"
                + neutralized(EmbeddingText.of(reply.title(), reply.body())) + "\n</issue>";
        String sources = reply.sources().isEmpty()
                ? "The drafting model was shown no earlier answered issues."
                : reply.sources().stream().map(ReplyJudgePrompt::sourceBlock).collect(Collectors.joining("\n\n"));
        String draft = "<reply kind=\"" + reply.kind() + "\">\n"
                + neutralized(reply.reply().strip()) + "\n</reply>";
        String realAnswer =
                "<real_answer>\n" + neutralized(cut(reply.realAnswer(), MAX_REAL_ANSWER_CHARS)) + "\n</real_answer>";
        String user = issue + "\n\n" + sources + "\n\n" + draft + "\n\n" + realAnswer;
        return new LlmRequest(PURPOSE, version, instructions, user, OUTPUT_SCHEMA);
    }

    /** The retry after an invalid answer: the same request, with the error at the end. */
    LlmRequest retryRequest(ReplyToJudge reply, String error) {
        LlmRequest first = request(reply);
        String user = first.user() + "\n\nYour previous answer was not valid: " + error
                + ". Answer again with one JSON object and nothing else.";
        return new LlmRequest(PURPOSE, version, instructions, user, OUTPUT_SCHEMA);
    }

    private static String sourceBlock(KnowledgeSource source) {
        return "<source number=\"" + source.number() + "\">\n"
                + "<title>" + neutralized(source.title().strip()) + "</title>\n"
                + "<answer>\n" + neutralized(cut(source.answer(), MAX_ANSWER_CHARS)) + "\n</answer>\n"
                + "</source>";
    }

    private static String cut(String text, int maxChars) {
        String stripped = text.strip();
        return stripped.length() > maxChars ? stripped.substring(0, maxChars).strip() + " [...]" : stripped;
    }

    /** Untrusted text (CLAUDE.md) must not be able to close or open one of our delimiters. */
    private static String neutralized(String text) {
        return DELIMITER_TAG.matcher(text).replaceAll("&lt;");
    }
}
