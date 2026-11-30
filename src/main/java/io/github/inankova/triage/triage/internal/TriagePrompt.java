package io.github.inankova.triage.triage.internal;

import io.github.inankova.triage.llm.LlmRequest;
import io.github.inankova.triage.triage.TriageClassifier;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/**
 * One version of the triage prompt (DESIGN §8.3). The instructions come from {@code prompts/triage/<version>.st} and
 * go into the system message; the issue goes into the user message inside {@code <issue>} delimiters, prepared by
 * {@link PromptInput}.
 *
 * <p>The instructions come first and never change between issues, so a local model can reuse its work on them from
 * one call to the next and only has to read the issue. A released version is never edited (CLAUDE.md): a change means
 * a new file, {@code v2.st}, so every stored result can say exactly which prompt produced it.
 *
 * <p>v1 has no template variables, so the file is used as written.
 */
final class TriagePrompt {

    /** Model calls for triage are logged under this purpose. */
    static final String PURPOSE = TriageClassifier.PURPOSE;

    private final String version;

    private final String instructions;

    private TriagePrompt(String version, String instructions) {
        this.version = version;
        this.instructions = instructions;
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
            return new TriagePrompt(version, text.strip());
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
        String user = request(title, body).user() + "\n\nYour previous answer was not valid: " + error
                + ". Answer again with one JSON object and nothing else.";
        return new LlmRequest(PURPOSE, version, instructions, user);
    }

    /** The request for one issue. */
    LlmRequest request(String title, String body) {
        String issue = """
                <issue>
                <title>%s</title>
                <body>
                %s
                </body>
                </issue>""".formatted(PromptInput.title(title), PromptInput.body(body));
        return new LlmRequest(PURPOSE, version, instructions, issue);
    }
}
