package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.issues.Category;

/**
 * The result for one issue: what was expected, what the classifier predicted and how sure it was.
 *
 * @param predicted {@code null} when the classifier gave no answer
 * @param check whether the classifier's output could be used
 */
public record EvalOutcome(int number, Category expected, Category predicted, double confidence, OutputCheck check) {

    /** An answer given at once. */
    public EvalOutcome(int number, Category expected, Category predicted, double confidence) {
        this(number, expected, predicted, confidence, OutputCheck.VALID);
    }

    public boolean correct() {
        return predicted != null && expected == predicted;
    }
}
