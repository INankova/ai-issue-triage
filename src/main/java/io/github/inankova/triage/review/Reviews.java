package io.github.inankova.triage.review;

import io.github.inankova.triage.issues.Category;
import java.util.List;
import java.util.Optional;

/** A reviewer works through a queue and accepts or corrects the newest classification of an issue (P4.2, P4.3). */
public interface Reviews {

    /**
     * Accepts the model's category.
     *
     * @throws ReviewException if the rules refuse it, for example because the classification isn't the newest
     */
    ReviewDecision accept(String repo, int number, long resultId);

    /**
     * Replaces the model's category with the right one.
     *
     * @throws ReviewException if the rules refuse it, for example because {@code category} is the model's own answer
     */
    ReviewDecision correct(String repo, int number, long resultId, Category category);

    /** The decision on a classification, or empty while nobody has decided. */
    Optional<ReviewDecision> decisionFor(long resultId);

    /** What waits for a reviewer, least certain first, with counts per status (P4.3). */
    ReviewQueue queue(String repo);

    /** How often reviewers accepted the model's category (P4.4). */
    ReviewAgreement agreement();

    /** One label per reviewed issue, from the newest decision on it, by issue number (P4.6). */
    List<ReviewedLabel> reviewedLabels();
}
