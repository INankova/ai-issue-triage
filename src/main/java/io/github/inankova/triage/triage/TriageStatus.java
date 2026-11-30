package io.github.inankova.triage.triage;

/** What happens to a classification next (DESIGN §7, §8.5). */
public enum TriageStatus {
    /** Confident enough to use without a human look (from P3.5). */
    AUTO_ACCEPTED,
    /** A valid result that a human should confirm. Until P3.5 adds a threshold, every valid result gets this status. */
    NEEDS_REVIEW,
    /** The model's answer stayed invalid after the retry, so a human classifies the issue. */
    INVALID_OUTPUT
}
