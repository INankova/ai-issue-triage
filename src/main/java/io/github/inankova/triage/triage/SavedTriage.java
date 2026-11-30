package io.github.inankova.triage.triage;

/**
 * A classification that was saved in {@code triage_result}.
 *
 * @param id the row's id
 * @param issueId the classified issue's row id
 */
public record SavedTriage(long id, long issueId, TriageStatus status, TriageOutcome outcome) {}
