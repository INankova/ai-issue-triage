package io.github.inankova.triage.triage;

import io.github.inankova.triage.issues.Category;
import java.time.Instant;

/**
 * One row of the issues page: an issue's newest classification next to its maintainers' label.
 *
 * @param predicted the model's category, or {@code null} when its output stayed invalid
 * @param actual the category the maintainers' labels give (DESIGN §8.1), or {@code null} when no label maps to one
 * @param confidence the model's confidence, or {@code null} with invalid output
 * @param classifiedAt when the newest classification was saved
 * @param resultId the newest classification's {@code triage_result} row, which a review decision points at (P4.3)
 */
public record TriagedIssue(
        int number,
        String title,
        Category predicted,
        Category actual,
        Double confidence,
        TriageStatus status,
        Instant classifiedAt,
        long resultId) {

    /** Whether the model and the maintainers chose different categories; false when either side has none. */
    public boolean disagrees() {
        return predicted != null && actual != null && predicted != actual;
    }

    /** Whether a human still has to look at it. */
    public boolean needsReview() {
        return status == TriageStatus.NEEDS_REVIEW || status == TriageStatus.INVALID_OUTPUT;
    }
}
