package io.github.inankova.triage.similarity.internal;

import io.github.inankova.triage.llm.LlmRequest;
import io.github.inankova.triage.similarity.EmbeddingText;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * One version of the duplicate judge's prompt (DESIGN §9 step 4, ROADMAP P5.5), like the triage prompt (DESIGN §8.3).
 * The instructions come from {@code prompts/duplicate/<version>.st} and go into the system message. The new issue and
 * the candidates go into the user message inside delimiters, as {@link EmbeddingText} prepares them. A released
 * version is never edited (CLAUDE.md).
 */
final class JudgePrompt {

    /** Model calls of the duplicate judge are logged under this purpose. */
    static final String PURPOSE = "duplicate-judge";

    /**
     * Each candidate's body is cut much shorter than the new issue's, so ten of them still make a prompt a local model
     * reads in seconds: about 2,000 characters for the issue plus ten times this.
     */
    static final int MAX_CANDIDATE_BODY_CHARS = 500;

    /** The answer's shape, sent as structured output so the model can only produce JSON like this (P3.6). */
    static final String OUTPUT_SCHEMA = """
            {
              "type": "object",
              "properties": {
                "duplicateOf": {"type": ["integer", "null"]},
                "confidence": {"type": "number", "minimum": 0, "maximum": 1},
                "rationale": {"type": "string"}
              },
              "required": ["duplicateOf", "confidence", "rationale"]
            }""";

    /** The start of one of our own tags, such as {@code </issue>} or {@code <candidate}, written inside issue text. */
    private static final Pattern DELIMITER_TAG =
            Pattern.compile("<(?=/?(?:issue|candidate)\\b)", Pattern.CASE_INSENSITIVE);

    private final String version;

    private final String instructions;

    private JudgePrompt(String version, String instructions) {
        this.version = version;
        this.instructions = instructions;
    }

    /** An issue as the prompt shows it. */
    record Text(int number, String title, String body) {}

    /** Loads a version, such as {@code v1}, from the classpath. */
    static JudgePrompt load(String version) {
        String path = "prompts/duplicate/" + version + ".st";
        try (InputStream in = JudgePrompt.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalArgumentException("No such prompt: " + path);
            }
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
            return new JudgePrompt(version, text.strip());
        } catch (IOException e) {
            throw new UncheckedIOException("Can't read " + path, e);
        }
    }

    String version() {
        return version;
    }

    /** The request for one new issue and its candidates, nearest first. */
    LlmRequest request(Text issue, List<Text> candidates) {
        String user = "<issue number=\"" + issue.number() + "\">\n" + text(issue, Integer.MAX_VALUE) + "\n</issue>\n\n"
                + candidates.stream()
                        .map(candidate -> "<candidate number=\"" + candidate.number() + "\">\n"
                                + text(candidate, MAX_CANDIDATE_BODY_CHARS) + "\n</candidate>")
                        .collect(Collectors.joining("\n\n"));
        return new LlmRequest(PURPOSE, version, instructions, user, OUTPUT_SCHEMA);
    }

    /** The retry after an invalid answer: the same request, with the error after the candidates. */
    LlmRequest retryRequest(Text issue, List<Text> candidates, String error) {
        LlmRequest first = request(issue, candidates);
        String user = first.user() + "\n\nYour previous answer was not valid: " + error
                + ". Answer again with one JSON object and nothing else.";
        return new LlmRequest(PURPOSE, version, instructions, user, OUTPUT_SCHEMA);
    }

    /**
     * The issue's text as {@link EmbeddingText} shortens it, its body cut further to {@code maxBodyChars}, and unable to
     * close or open the delimiters (issue text is untrusted, CLAUDE.md).
     */
    private static String text(Text issue, int maxBodyChars) {
        String body = issue.body() == null ? "" : issue.body();
        String text = EmbeddingText.of(issue.title(), body);
        String title = issue.title().strip();
        if (text.length() - title.length() > maxBodyChars) {
            text = text.substring(0, title.length() + maxBodyChars).strip();
        }
        return DELIMITER_TAG.matcher(text).replaceAll("&lt;");
    }
}
