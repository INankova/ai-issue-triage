package io.github.inankova.triage.web;

import io.github.inankova.triage.issues.Category;
import io.github.inankova.triage.triage.TriageStatus;
import io.github.inankova.triage.triage.TriagedIssue;
import java.time.Instant;

/**
 * One issue in {@code GET /api/issues} (ROADMAP P8.9): its newest classification next to its maintainers' label, as a
 * row of the issues page shows it. The database id that the page's forms need stays out.
 *
 * @param predicted the model's category, or {@code null} when its output stayed invalid
 * @param actual the category the maintainers' labels give, or {@code null} when no label maps to one
 * @param confidence the model's confidence, or {@code null} with invalid output
 * @param disagrees whether the model and the maintainers chose different categories; false when either side has none
 */
record IssueSummaryResponse(
        int number,
        String title,
        Category predicted,
        Category actual,
        Double confidence,
        TriageStatus status,
        Instant classifiedAt,
        boolean disagrees) {

    static IssueSummaryResponse of(TriagedIssue issue) {
        return new IssueSummaryResponse(
                issue.number(),
                issue.title(),
                issue.predicted(),
                issue.actual(),
                issue.confidence(),
                issue.status(),
                issue.classifiedAt(),
                issue.disagrees());
    }
}
