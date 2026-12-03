package io.github.inankova.triage.triage;

import io.github.inankova.triage.issues.Category;

/**
 * One saved classification with the number of its issue, for code that holds a classification's id, such as a review
 * decision (ROADMAP P4.6).
 *
 * @param category the model's category, or {@code null} when its output stayed invalid
 */
public record ClassificationRef(long resultId, int number, Category category) {}
