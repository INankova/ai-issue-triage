package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.issues.Category;

/**
 * Precision, recall and F1 for one category (EVALUATION §3.1).
 *
 * @param expected how many issues really are this category (also called its support)
 * @param predicted how many issues the classifier put in this category
 * @param correct how many of those predictions were right (the true positives)
 * @param precision correct / predicted: when we say BUG, how often is it a bug?
 * @param recall correct / expected: of the real bugs, how many did we catch?
 * @param f1 the harmonic mean of precision and recall, which is low when either of them is
 */
public record CategoryMetrics(
        Category category, int expected, int predicted, int correct, double precision, double recall, double f1) {

    static CategoryMetrics of(Category category, ConfusionMatrix matrix) {
        int correct = matrix.count(category, category);
        int expected = matrix.expected(category);
        int predicted = matrix.predicted(category);
        double precision = Ratio.of(correct, predicted);
        double recall = Ratio.of(correct, expected);
        double f1 = precision + recall == 0 ? 0 : 2 * precision * recall / (precision + recall);
        return new CategoryMetrics(category, expected, predicted, correct, precision, recall, f1);
    }

    /** Whether the category is expected or predicted at least once; only those count in macro-F1. */
    boolean appears() {
        return expected > 0 || predicted > 0;
    }
}
