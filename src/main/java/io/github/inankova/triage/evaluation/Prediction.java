package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.issues.Category;
import java.util.Objects;

/**
 * A classifier's answer for one issue.
 *
 * @param category {@code null} only when there is no answer ({@link #noAnswer})
 * @param confidence how sure the classifier is, from 0 to 1; the coverage curve sorts predictions by it
 * @param check whether the output could be used
 */
public record Prediction(Category category, double confidence, OutputCheck check) {

    public Prediction {
        Objects.requireNonNull(check, "check");
        if (check.hasAnswer() != (category != null)) {
            throw new IllegalArgumentException(
                    check.hasAnswer() ? check + " needs a category" : check + " means there is no category");
        }
        if (!(confidence >= 0 && confidence <= 1)) { // written this way so that NaN fails too
            throw new IllegalArgumentException("confidence must be between 0 and 1, was " + confidence);
        }
    }

    /** An answer given at once, as baselines always do. */
    public Prediction(Category category, double confidence) {
        this(category, confidence, OutputCheck.VALID);
    }

    /**
     * No usable answer, because the output stayed invalid or the call failed. It scores as a miss for the real
     * category, never as a prediction of another one, and with confidence 0 it is never auto-accepted.
     */
    public static Prediction noAnswer(OutputCheck why) {
        return new Prediction(null, 0.0, why);
    }
}
