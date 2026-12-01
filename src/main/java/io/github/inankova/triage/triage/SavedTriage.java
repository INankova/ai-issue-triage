package io.github.inankova.triage.triage;

/**
 * A classification that was saved in {@code triage_result}.
 *
 * @param id the row's id
 * @param issueId the classified issue's row id
 * @param reused true when the issue hadn't changed since an earlier valid result, so that result was returned without
 *     calling the model again (P3.8)
 */
public record SavedTriage(long id, long issueId, TriageStatus status, TriageOutcome outcome, boolean reused) {}
