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
 */
public record ConfusionMatrix(Map<Category, Map<Category, Integer>> counts) {

    public static ConfusionMatrix of(List<EvalOutcome> outcomes) {
        Map<Category, Map<Category, Integer>> counts = new EnumMap<>(Category.class);
        for (Category expected : Category.values()) {
            Map<Category, Integer> row = new EnumMap<>(Category.class);
            for (Category predicted : Category.values()) {
                row.put(predicted, 0);
            }
            counts.put(expected, row);
        }
        for (EvalOutcome outcome : outcomes) {
            counts.get(outcome.expected()).merge(outcome.predicted(), 1, Integer::sum);
        }
        // EnumMap keeps the categories in declared order, so reports always list them the same way.
        counts.replaceAll((expected, row) -> Collections.unmodifiableMap(row));
        return new ConfusionMatrix(Collections.unmodifiableMap(counts));
    }

    public int count(Category expected, Category predicted) {
        return counts.get(expected).get(predicted);
    }

    /** How many issues really are this category: the row total. */
    public int expected(Category category) {
        return counts.get(category).values().stream()
                .mapToInt(Integer::intValue)
                .sum();
    }

    /** How many issues the classifier put in this category: the column total. */
    public int predicted(Category category) {
        return counts.values().stream().mapToInt(row -> row.get(category)).sum();
    }

    public int total() {
        return counts.values().stream()
                .flatMap(row -> row.values().stream())
                .mapToInt(Integer::intValue)
                .sum();
    }
}
