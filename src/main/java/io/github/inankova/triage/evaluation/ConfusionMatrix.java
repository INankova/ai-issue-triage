package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.issues.Category;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * How often each expected category was predicted as each category: rows are the expected category, columns the
 * predicted one. Every category has a row and a column, even when all its counts are 0. Precision and recall are read
 * from it: the diagonal holds the correct predictions.
 *
 * @param unanswered per expected category, the issues that got no answer at all (invalid output or a failed call):
 *     they count against recall, but as a prediction of no category
 */
public record ConfusionMatrix(Map<Category, Map<Category, Integer>> counts, Map<Category, Integer> unanswered) {

    public static ConfusionMatrix of(List<EvalOutcome> outcomes) {
        Map<Category, Map<Category, Integer>> counts = new EnumMap<>(Category.class);
        Map<Category, Integer> unanswered = new EnumMap<>(Category.class);
        for (Category expected : Category.values()) {
            Map<Category, Integer> row = new EnumMap<>(Category.class);
            for (Category predicted : Category.values()) {
                row.put(predicted, 0);
            }
            counts.put(expected, row);
            unanswered.put(expected, 0);
        }
        for (EvalOutcome outcome : outcomes) {
            if (outcome.predicted() == null) {
                unanswered.merge(outcome.expected(), 1, Integer::sum);
            } else {
                counts.get(outcome.expected()).merge(outcome.predicted(), 1, Integer::sum);
            }
        }
        // EnumMap keeps the categories in declared order, so reports always list them the same way.
        counts.replaceAll((expected, row) -> Collections.unmodifiableMap(row));
        return new ConfusionMatrix(Collections.unmodifiableMap(counts), Collections.unmodifiableMap(unanswered));
    }

    public int count(Category expected, Category predicted) {
        return counts.get(expected).get(predicted);
    }

    /** How many issues of this category got no answer. */
    public int unanswered(Category expected) {
        return unanswered.get(expected);
    }

    /** How many issues really are this category: the row total, answered or not. */
    public int expected(Category category) {
        int answered = counts.get(category).values().stream()
                .mapToInt(Integer::intValue)
                .sum();
        return answered + unanswered(category);
    }

    /** How many issues the classifier put in this category: the column total. */
    public int predicted(Category category) {
        return counts.values().stream().mapToInt(row -> row.get(category)).sum();
    }

    public int total() {
        int answered = counts.values().stream()
                .flatMap(row -> row.values().stream())
                .mapToInt(Integer::intValue)
                .sum();
        return answered
                + unanswered.values().stream().mapToInt(Integer::intValue).sum();
    }
}
