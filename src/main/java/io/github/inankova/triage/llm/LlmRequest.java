package io.github.inankova.triage.llm;

import java.util.Objects;

/**
 * One chat request to a language model.
 *
 * @param purpose what the call is for, such as {@code triage}; costs are reported per purpose
 * @param promptVersion the version of the prompt template, such as {@code v1}, or {@code null} for an unversioned
 *     prompt like the smoke test
 * @param system the instructions; an empty string sends none
 * @param user the user message, which for triage holds the issue text inside delimiters
 * @param outputSchema a JSON Schema the answer must follow, or {@code null}. A provider that supports structured output,
 *     such as Ollama, then only produces JSON of that shape; others ignore it (P3.6)
 */
public record LlmRequest(String purpose, String promptVersion, String system, String user, String outputSchema) {

    public LlmRequest {
        Objects.requireNonNull(purpose, "purpose");
        Objects.requireNonNull(system, "system");
        Objects.requireNonNull(user, "user");
    }

    /** A request whose answer is free text. */
    public LlmRequest(String purpose, String promptVersion, String system, String user) {
        this(purpose, promptVersion, system, user, null);
    }

    /** The same request, with the answer held to a JSON Schema. */
    public LlmRequest withOutputSchema(String schema) {
        return new LlmRequest(purpose, promptVersion, system, user, schema);
    }
}
