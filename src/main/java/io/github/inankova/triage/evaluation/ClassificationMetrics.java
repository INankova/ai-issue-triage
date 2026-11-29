package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.issues.Category;
import java.util.Arrays;
import java.util.List;

/**
 * The classification metrics of one run (EVALUATION §3.1).
 *
 * @param correct how many issues got the right category
 * @param accuracy correct / total; easy to read, but a large category can hide a bad small one
 * @param macroF1 the average F1 over the categories that are expected or predicted at least once, each counted equally
 *     however many issues it has: the headline number
 * @param categories one entry per category, in declared order
 */
public record ClassificationMetrics(
        int total,
        int correct,
        double accuracy,
        double macroF1,
        List<CategoryMetrics> categories,
        ConfusionMatrix confusion) {

    public static ClassificationMetrics of(List<EvalOutcome> outcomes) {
        ConfusionMatrix confusion = ConfusionMatrix.of(outcomes);
        List<CategoryMetrics> categories = Arrays.stream(Category.values())
                .map(category -> CategoryMetrics.of(category, confusion))
                .toList();
        int correct = (int) outcomes.stream().filter(EvalOutcome::correct).count();
        // A category that never appears would add an F1 of 0 and pull the average down for no reason.
        double macroF1 = categories.stream()
                .filter(CategoryMetrics::appears)
                .mapToDouble(CategoryMetrics::f1)
                .average()
                .orElse(0);
        return new ClassificationMetrics(
                outcomes.size(), correct, Ratio.of(correct, outcomes.size()), macroF1, categories, confusion);
    }

    public CategoryMetrics forCategory(Category category) {
        return categories.stream()
                .filter(metrics -> metrics.category() == category)
                .findFirst()
                .orElseThrow();
    }
}
