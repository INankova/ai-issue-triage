package io.github.inankova.triage.evaluation;

import java.util.List;
import java.util.Locale;

/** Picks a baseline classifier by the name given to the eval command (EVALUATION §4, §7). */
public final class Baselines {

    private Baselines() {}

    /**
     * Creates {@code b0} (majority class) or {@code b1} (keyword rules), trained on the train pool. The name is not
     * case-sensitive.
     */
    public static Classifier create(String name, List<DatasetRow> train) {
        return switch (name.toLowerCase(Locale.ROOT)) {
            case "b0" -> MajorityClassifier.trainedOn(train);
            case "b1" ->
                new KeywordClassifier(MajorityClassifier.trainedOn(train).category());
            default -> throw new IllegalArgumentException("Unknown classifier: " + name + ". Known: b0, b1");
        };
    }
}
