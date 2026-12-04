package io.github.inankova.triage.similarity;

import java.util.List;

/**
 * What the duplicate check decided for one issue (DESIGN §9 step 4, ROADMAP P5.5).
 *
 * @param candidates the earlier issues the judge was shown, nearest first
 * @param verdict the judge's checked answer; {@code null} with invalid output or no candidates
 * @param error why the answer was invalid, or {@code null}
 * @param callId the {@code llm_call} row of the last attempt, or {@code null} when no model was asked
 * @param attempts 2 when the first answer was invalid; 0 when no model was asked
 */
public record DuplicateDecision(
        int number,
        List<Integer> candidates,
        Status status,
        DuplicateVerdict verdict,
        String error,
        Long callId,
        String model,
        String promptVersion,
        int attempts) {

    public enum Status {
        /** The judge chose one of the candidates as the original. */
        DUPLICATE,
        /** The judge found no candidate that reports the same problem. */
        NOT_DUPLICATE,
        /** The answer stayed invalid after the retry; a human has to look. */
        INVALID_OUTPUT,
        /** No earlier issue to compare with (no embedding yet, or nothing came before it), so no model was asked. */
        NO_CANDIDATES
    }

    /** The number of the original the judge chose, or {@code null}. */
    public Integer duplicateOf() {
        return verdict == null ? null : verdict.duplicateOf();
    }
}
