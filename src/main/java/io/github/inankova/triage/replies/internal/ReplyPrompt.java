package io.github.inankova.triage.replies.internal;

import io.github.inankova.triage.llm.LlmRequest;
import io.github.inankova.triage.replies.KnowledgeSource;
import io.github.inankova.triage.similarity.EmbeddingText;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * One version of the reply prompt (DESIGN §10, ROADMAP P7.2), built like the duplicate judge's. The instructions come
 * from {@code prompts/reply/<version>.st} and go into the system message. The new issue and its sources go into the
 * user message inside delimiters. A released version is never edited (CLAUDE.md).
 */
final class ReplyPrompt {

    /** Model calls that draft replies are logged under this purpose. */
    static final String PURPOSE = "reply";

    /**
     * Each source's answer is cut to this many characters: about half of the answers are shorter (median 574), and five
     * sources plus the issue stay near 2,000 tokens, which a local model reads in seconds.
     */
    static final int MAX_ANSWER_CHARS = 800;

    /** The answer's shape, sent as structured output so the model can only produce JSON like this (P3.6). */
    static final String OUTPUT_SCHEMA = """
            {
              "type": "object",
              "properties": {
                "kind": {"type": "string", "enum": ["ANSWER", "NEEDS_INFO"]},
                "body": {"type": "string"},
                "citations": {"type": "array", "items": {"type": "integer"}}
              },
              "required": ["kind", "body", "citations"]
            }""";

    /** The start of one of our own tags, such as {@code </issue>} or {@code <source}, written inside the text. */
    private static final Pattern DELIMITER_TAG =
            Pattern.compile("<(?=/?(?:issue|source|title|answer)\\b)", Pattern.CASE_INSENSITIVE);

    private final String version;

    private final String instructions;

    private ReplyPrompt(String version, String instructions) {
        this.version = version;
        this.instructions = instructions;
    }

    /** The issue a reply is drafted for, as the prompt shows it. */
    record Text(int number, String title, String body) {}

    /** Loads a version, such as {@code v1}, from the classpath. */
    static ReplyPrompt load(String version) {
        String path = "prompts/reply/" + version + ".st";
        try (InputStream in = ReplyPrompt.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalArgumentException("No such prompt: " + path);
            }
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
            return new ReplyPrompt(version, text.strip());
        } catch (IOException e) {
            throw new UncheckedIOException("Can't read " + path, e);
        }
    }

    String version() {
        return version;
    }

    /** The request for one issue and its sources, nearest first. */
    LlmRequest request(Text issue, List<KnowledgeSource> sources) {
        String issueBlock = "<issue number=\"" + issue.number() + "\">\n"
                + neutralized(EmbeddingText.of(issue.title(), issue.body())) + "\n</issue>";
        String sourceBlocks = sources.isEmpty()
                ? "No earlier answered issues were found."
                : sources.stream().map(ReplyPrompt::sourceBlock).collect(Collectors.joining("\n\n"));
        return new LlmRequest(PURPOSE, version, instructions, issueBlock + "\n\n" + sourceBlocks, OUTPUT_SCHEMA);
    }

    /** The retry after an invalid answer: the same request, with the error after the sources. */
    LlmRequest retryRequest(Text issue, List<KnowledgeSource> sources, String error) {
        LlmRequest first = request(issue, sources);
        String user = first.user() + "\n\nYour previous answer was not valid: " + error
                + ". Answer again with one JSON object and nothing else.";
        return new LlmRequest(PURPOSE, version, instructions, user, OUTPUT_SCHEMA);
    }

    private static String sourceBlock(KnowledgeSource source) {
        String answer = source.answer().strip();
        if (answer.length() > MAX_ANSWER_CHARS) {
            answer = answer.substring(0, MAX_ANSWER_CHARS).strip() + " [...]";
        }
        return "<source number=\"" + source.number() + "\">\n"
                + "<title>" + neutralized(source.title().strip()) + "</title>\n"
                + "<answer>\n" + neutralized(answer) + "\n</answer>\n"
                + "</source>";
    }

    /** Issue text is untrusted (CLAUDE.md): it must not be able to close or open one of our delimiters. */
    private static String neutralized(String text) {
        return DELIMITER_TAG.matcher(text).replaceAll("&lt;");
    }
}
