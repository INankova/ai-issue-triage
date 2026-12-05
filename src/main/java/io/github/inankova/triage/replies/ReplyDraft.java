package io.github.inankova.triage.replies;

import java.util.List;

/**
 * A suggested reply to one issue (DESIGN §10, ROADMAP P7.2). Only a human approves a draft, and nothing is posted to
 * GitHub (CLAUDE.md).
 *
 * @param kind {@code null} with invalid output
 * @param body the reply in Markdown; untrusted model output, so a page must escape it; {@code null} with invalid output
 * @param citations the sources the body cites, as issue numbers; each one is one of {@code sources}
 * @param sources the answered issues the model was shown, nearest first; empty for the Stack Overflow reply
 * @param error why the model's answer was invalid, or {@code null}
 * @param callId the {@code llm_call} row of the last attempt, or {@code null} when no model was asked
 * @param promptVersion such as {@code v1}, or the template's version for the Stack Overflow reply
 * @param attempts 2 when the first answer was invalid; 0 when no model was asked
 */
public record ReplyDraft(
        int number,
        Status status,
        ReplyKind kind,
        String body,
        List<Integer> citations,
        List<Integer> sources,
        String error,
        Long callId,
        String model,
        String promptVersion,
        int attempts) {

    public enum Status {
        /** A valid draft that waits for a reviewer. */
        DRAFT,
        /** The model's answer stayed invalid after the retry, so there is nothing to review. */
        INVALID_OUTPUT,
        /** A reviewer approved it (P7.3). It is stored as approved, never posted to GitHub. */
        APPROVED,
        /** A reviewer rejected it (P7.3). */
        REJECTED
    }
}
