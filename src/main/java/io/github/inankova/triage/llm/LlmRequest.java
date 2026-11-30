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
 */
public record LlmRequest(String purpose, String promptVersion, String system, String user) {

    public LlmRequest {
        Objects.requireNonNull(purpose, "purpose");
        Objects.requireNonNull(system, "system");
        Objects.requireNonNull(user, "user");
    }
}
