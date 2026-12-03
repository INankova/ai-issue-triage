package io.github.inankova.triage.review;

import io.github.inankova.triage.issues.Category;
import java.time.Instant;

/**
 * The category a reviewer gave an issue, from the newest decision on it (ROADMAP P4.6). This is feedback data: a new
 * labelled set, next to the labels the maintainers gave.
 *
 * @param category the model's category when the decision accepted it, otherwise the reviewer's correction
 * @param predicted the model's category, or {@code null} when its output stayed invalid
 */
public record ReviewedLabel(int number, Category category, Decision decision, Category predicted, Instant decidedAt) {}
