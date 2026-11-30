package io.github.inankova.triage.evaluation;

/**
 * Whether a classifier's output could be used (EVALUATION §3.1, "invalid-output rate"). Baselines always answer; a
 * language model sometimes needs its retry, and sometimes gives no usable answer at all.
 */
public enum OutputCheck {
    /** Answered at once. */
    VALID,
    /** The model's first answer was invalid and the retry fixed it (DESIGN §8.4). */
    VALID_AFTER_RETRY,
    /** The model's answer stayed invalid after the retry, so there is no answer. */
    INVALID,
    /** The model call failed, for example with a timeout, so there is no answer. */
    CALL_FAILED;

    /** Whether there is a category to score. */
    boolean hasAnswer() {
        return this == VALID || this == VALID_AFTER_RETRY;
    }
}
