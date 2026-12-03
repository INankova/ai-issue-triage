package io.github.inankova.triage.triage;

import io.github.inankova.triage.issues.Category;
import java.time.Instant;
import java.util.List;

/**
 * An issue with every classification it got, for the issue detail page (ROADMAP P4.1).
 *
 * @param body the issue text as GitHub has it; untrusted, so a page must escape it
 * @param actual the category the maintainers' labels give, or {@code null} when no label maps to one
 * @param results newest first; never empty
 */
public record TriagedIssueDetail(
        int number,
        String title,
        String body,
        String htmlUrl,
        List<String> labels,
        Category actual,
        List<Result> results) {

    /** The newest classification. */
    public Result latest() {
        return results.getFirst();
    }

    /**
     * One saved classification. With invalid output only {@code error} is set, and the answer fields are {@code null}.
     *
     * @param id the {@code triage_result} row, which a review decision points at (P4.2)
     */
    public record Result(
            long id,
            Category category,
            Boolean regression,
            Double confidence,
            String rationale,
            TriageStatus status,
            String error,
            String model,
            String promptVersion,
            int attempts,
            Instant classifiedAt) {}
}
