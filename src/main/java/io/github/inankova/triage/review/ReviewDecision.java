package io.github.inankova.triage.review;

import io.github.inankova.triage.issues.Category;
import java.time.Instant;

/**
 * A reviewer's decision on one classification, a row in {@code review_decision} (ROADMAP P4.2).
 *
 * @param triageResultId the classification it decides on
 * @param correctedCategory the right category when the decision is {@link Decision#CORRECT}, otherwise {@code null}
 */
public record ReviewDecision(
        long id, long triageResultId, Decision decision, Category correctedCategory, Instant decidedAt) {}
