package io.github.inankova.triage.issues;

/** Why an issue is left out of every dataset (EVALUATION §2.1). */
public enum Exclusion {
    /** Opened by a GitHub App such as Dependabot. */
    BOT_AUTHOR,
    /** Carries a label for automated or copied work, such as a forward port or a dependency upgrade. */
    EXCLUDED_LABEL
}
