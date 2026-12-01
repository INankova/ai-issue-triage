package io.github.inankova.triage.triage;

/** Which classified issues the issues page shows (ROADMAP P4.1). */
public enum TriageFilter {
    /** Every classified issue. */
    ALL,
    /** Issues whose predicted category differs from the one their maintainers' labels give. */
    DISAGREEMENTS,
    /** Issues a human still has to look at: {@code NEEDS_REVIEW} and {@code INVALID_OUTPUT}. */
    NEEDS_REVIEW
}
