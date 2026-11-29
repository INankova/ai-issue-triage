package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.issues.Category;
import java.util.Objects;

/**
 * A classifier's answer for one issue.
 *
 * @param confidence how sure the classifier is, from 0 to 1; the coverage curve sorts predictions by it
 */
public record Prediction(Category category, double confidence) {

    public Prediction {
        Objects.requireNonNull(category, "category");
        if (!(confidence >= 0 && confidence <= 1)) { // written this way so that NaN fails too
            throw new IllegalArgumentException("confidence must be between 0 and 1, was " + confidence);
        }
    }
}
