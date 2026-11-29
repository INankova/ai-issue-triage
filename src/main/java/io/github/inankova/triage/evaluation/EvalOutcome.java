package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.issues.Category;

/** The result for one issue: what was expected, what the classifier predicted and how sure it was. */
public record EvalOutcome(int number, Category expected, Category predicted, double confidence) {

    public boolean correct() {
        return expected == predicted;
    }
}
