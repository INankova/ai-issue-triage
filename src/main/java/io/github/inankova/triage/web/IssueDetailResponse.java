package io.github.inankova.triage.web;

import io.github.inankova.triage.issues.Category;
import io.github.inankova.triage.review.Decision;
import io.github.inankova.triage.review.ReviewDecision;
import io.github.inankova.triage.triage.TriageStatus;
import io.github.inankova.triage.triage.TriagedIssueDetail;
import java.time.Instant;
import java.util.List;

/**
 * One issue in {@code GET /api/issues/{number}} (ROADMAP P8.9): every classification it got and the review decision on
 * the newest. The issue text stays on GitHub, where {@code htmlUrl} points; the API never returns it.
 *
 * @param actual the category the maintainers' labels give, or {@code null} when no label maps to one
 * @param classifications newest first; never empty
 * @param review the decision on the newest classification, or {@code null} before a reviewer made one
 */
record IssueDetailResponse(
        int number,
        String title,
        String htmlUrl,
        List<String> labels,
        Category actual,
        List<Classification> classifications,
        Review review) {

    /** @param decision the decision on the newest classification, or {@code null} when there is none */
    static IssueDetailResponse of(TriagedIssueDetail issue, ReviewDecision decision) {
        return new IssueDetailResponse(
                issue.number(),
                issue.title(),
                issue.htmlUrl(),
                issue.labels(),
                issue.actual(),
                issue.results().stream().map(Classification::of).toList(),
                decision == null ? null : new Review(decision.decision(), decision.correctedCategory()));
    }

    /**
     * One saved classification. With invalid output the answer fields are {@code null}.
     *
     * @param regression whether the model thinks it is a regression, or {@code null} with invalid output
     */
    record Classification(
            Category category,
            Boolean regression,
            Double confidence,
            String rationale,
            TriageStatus status,
            String model,
            String promptVersion,
            Instant classifiedAt) {

        static Classification of(TriagedIssueDetail.Result result) {
            return new Classification(
                    result.category(),
                    result.regression(),
                    result.confidence(),
                    result.rationale(),
                    result.status(),
                    result.model(),
                    result.promptVersion(),
                    result.classifiedAt());
        }
    }

    /**
     * A reviewer's decision on the newest classification.
     *
     * @param correctedCategory the right category when the decision is {@link Decision#CORRECT}, otherwise {@code null}
     */
    record Review(Decision decision, Category correctedCategory) {}
}
