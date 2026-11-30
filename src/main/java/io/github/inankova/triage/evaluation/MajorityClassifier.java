package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.issues.Category;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * B0, the majority-class baseline (EVALUATION §4): it ignores the issue and always predicts the category that is most
 * common in the train pool. It sets the floor that any real classifier has to beat.
 */
public final class MajorityClassifier implements Classifier {

    private final Prediction prediction;

    private MajorityClassifier(Prediction prediction) {
        this.prediction = prediction;
    }

    /**
     * Learns the most common category from the train pool, never from the dataset being measured (EVALUATION §5). The
     * confidence is that category's share of the train pool. A tie goes to the category declared first.
     */
    public static MajorityClassifier trainedOn(List<DatasetRow> train) {
        if (train.isEmpty()) {
            throw new IllegalArgumentException("B0 needs at least one train issue");
        }
        Map<Category, Integer> counts = new EnumMap<>(Category.class);
        for (DatasetRow row : train) {
            counts.merge(row.truth().category(), 1, Integer::sum);
        }
        Category majority = null;
        int best = 0;
        for (Category category : Category.values()) {
            int count = counts.getOrDefault(category, 0);
            if (count > best) { // strictly greater, so the first category wins a tie
                majority = category;
                best = count;
            }
        }
        return new MajorityClassifier(new Prediction(majority, (double) best / train.size()));
    }

    /** The category this classifier always predicts. */
    public Category category() {
        return prediction.category();
    }

    @Override
    public String name() {
        return "B0-majority";
    }

    @Override
    public Prediction classify(IssueText issue) {
        return prediction;
    }
}
