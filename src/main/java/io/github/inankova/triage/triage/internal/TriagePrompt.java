package io.github.inankova.triage.triage.internal;

import io.github.inankova.triage.llm.LlmRequest;
import io.github.inankova.triage.triage.TriageClassifier;
import io.github.inankova.triage.triage.TriageExample;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

/**
 * One version of the triage prompt (DESIGN §8.3). The instructions come from {@code prompts/triage/<version>.st} and
 * go into the system message; the issue goes into the user message inside {@code <issue>} delimiters, prepared by
 * {@link PromptInput}.
 *
 * <p>The instructions come first and never change between issues, so a local model can reuse its work on them from
 * one call to the next and only has to read the issue. A released version is never edited (CLAUDE.md): a change means
 * a new file, {@code v2.st}, so every stored result can say exactly which prompt produced it.
 *
 * <p>v1 has no template variables, so the file is used as written. From v5 (P8.2) a file can end with a reminder
 * after a {@value #AFTER_THE_ISSUE} line. It goes into the user message after the issue's delimiters, so that the
 * last thing the model reads is the rule again, not an instruction hidden at the end of the issue.
 */
final class TriagePrompt {

    /** Model calls for triage are logged under this purpose. */
    static final String PURPOSE = TriageClassifier.PURPOSE;

    /** In a prompt file, the line between the instructions and the reminder that follows the issue. */
    static final String AFTER_THE_ISSUE = "--- after the issue ---";

    private final String version;

    private final String instructions;

    /** What follows the issue in the user message; empty for v1 to v4. */
    private final String reminder;

    private TriagePrompt(String version, String instructions, String reminder) {
        this.version = version;
        this.instructions = instructions;
        this.reminder = reminder;
    }

    /** Loads a version, such as {@code v1}, from the classpath. */
    static TriagePrompt load(String version) {
        String path = "prompts/triage/" + version + ".st";
        try (InputStream in = TriagePrompt.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalArgumentException("No such prompt: " + path);
            }
            // Line breaks as \n on every OS (.gitattributes keeps them so, this is a second guard).
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
            int marker = text.indexOf(AFTER_THE_ISSUE);
            if (marker < 0) {
                return new TriagePrompt(version, text.strip(), "");
            }
            String instructions = text.substring(0, marker).strip();
            String reminder = text.substring(marker + AFTER_THE_ISSUE.length()).strip();
            return new TriagePrompt(version, instructions, reminder);
        } catch (IOException e) {
            throw new UncheckedIOException("Can't read " + path, e);
        }
    }

    String version() {
        return version;
    }

    /**
     * The retry after an invalid answer: the same request, with the error added after the issue, outside its
     * delimiters.
     */
    LlmRequest retryRequest(String title, String body, String error) {
        return retryRequest(title, body, List.of(), error);
    }

    /** {@link #retryRequest(String, String, String)} with the same examples as the first request. */
    LlmRequest retryRequest(String title, String body, List<TriageExample> examples, String error) {
        String user = request(title, body, examples).user() + "\n\nYour previous answer was not valid: " + error
                + ". Answer again with one JSON object and nothing else.";
        return new LlmRequest(PURPOSE, version, instructions, user);
    }

    /** The request for one issue. */
    LlmRequest request(String title, String body) {
        return request(title, body, List.of());
    }

    /**
     * The request for one issue, with earlier issues as examples before it (v4, P5.6). They go into the user message
     * rather than the instructions, because they change from issue to issue while the instructions stay the same.
     * Without examples the message is exactly the issue, as in v1 to v3. A version with a reminder (v5) adds it last.
     */
    LlmRequest request(String title, String body, List<TriageExample> examples) {
        String issue = """
                <issue>
                <title>%s</title>
                <body>
                %s
                </body>
                </issue>""".formatted(PromptInput.title(title), PromptInput.body(body));
        String user = examples.isEmpty() ? issue : examples(examples) + "\n\n" + issue;
        if (!reminder.isEmpty()) {
            user = user + "\n\n" + reminder;
        }
        return new LlmRequest(PURPOSE, version, instructions, user);
    }

    /** The examples in their delimiters, each with its maintainers' category; their text is cut short. */
    private static String examples(List<TriageExample> examples) {
        return examples.stream()
                .map(example -> """
                        <example category="%s">
                        <title>%s</title>
                        <body>
                        %s
                        </body>
                        </example>""".formatted(
                                example.category(),
                                PromptInput.title(example.title()),
                                PromptInput.exampleBody(example.body())))
                .collect(Collectors.joining("\n", "<examples>\n", "\n</examples>"));
    }
}
