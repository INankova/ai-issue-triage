package io.github.inankova.triage.triage.internal;

import io.github.inankova.triage.issues.Category;
import io.github.inankova.triage.issues.GroundTruth;
import io.github.inankova.triage.issues.LabelMapping;
import io.github.inankova.triage.triage.ClassificationRef;
import io.github.inankova.triage.triage.TriageFilter;
import io.github.inankova.triage.triage.TriageResults;
import io.github.inankova.triage.triage.TriageStatus;
import io.github.inankova.triage.triage.TriagedIssue;
import io.github.inankova.triage.triage.TriagedIssueDetail;
import io.github.inankova.triage.triage.TriagedIssueDetail.Result;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Reads classifications with plain SQL (ROADMAP P4.1). The maintainers' category isn't stored: it comes from the
 * issue's labels through {@link LabelMapping}, the same rule the eval datasets use (DESIGN §8.1).
 */
@Component
class TriageResultQueries implements TriageResults {

    private final JdbcClient jdbc;

    TriageResultQueries(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<TriagedIssue> list(String repo, TriageFilter filter) {
        // DISTINCT ON keeps one row per issue: with the ORDER BY, the newest result.
        List<TriagedIssue> newest = jdbc.sql("""
                        SELECT DISTINCT ON (t.issue_id)
                               i.number, i.title, i.labels, t.id, t.category, t.confidence, t.status, t.created_at
                        FROM triage_result t
                        JOIN issue i ON i.id = t.issue_id
                        WHERE i.repo = :repo
                        ORDER BY t.issue_id, t.id DESC
                        """)
                .param("repo", repo)
                .query((rs, row) -> new TriagedIssue(
                        rs.getInt("number"),
                        rs.getString("title"),
                        category(rs.getString("category")),
                        actualCategory(rs.getArray("labels")),
                        rs.getObject("confidence", Double.class),
                        TriageStatus.valueOf(rs.getString("status")),
                        classifiedAt(rs),
                        rs.getLong("id")))
                .list();
        return newest.stream()
                .filter(issue -> switch (filter) {
                    case ALL -> true;
                    case DISAGREEMENTS -> issue.disagrees();
                    case NEEDS_REVIEW -> issue.needsReview();
                })
                .sorted(Comparator.comparingInt(TriagedIssue::number).reversed())
                .toList();
    }

    @Override
    public Optional<TriagedIssueDetail> find(String repo, int number) {
        List<Result> results = jdbc.sql("""
                        SELECT t.id, t.category, t.is_regression, t.confidence, t.rationale, t.status, t.error,
                               t.model, t.prompt_version, t.attempts, t.created_at
                        FROM triage_result t
                        JOIN issue i ON i.id = t.issue_id
                        WHERE i.repo = :repo AND i.number = :number
                        ORDER BY t.id DESC
                        """)
                .param("repo", repo)
                .param("number", number)
                .query((rs, row) -> new Result(
                        rs.getLong("id"),
                        category(rs.getString("category")),
                        rs.getObject("is_regression", Boolean.class),
                        rs.getObject("confidence", Double.class),
                        rs.getString("rationale"),
                        TriageStatus.valueOf(rs.getString("status")),
                        rs.getString("error"),
                        rs.getString("model"),
                        rs.getString("prompt_version"),
                        rs.getInt("attempts"),
                        classifiedAt(rs)))
                .list();
        if (results.isEmpty()) {
            return Optional.empty(); // never classified, or not stored at all
        }
        return jdbc.sql(
                        "SELECT number, title, body, html_url, labels FROM issue WHERE repo = :repo AND number = :number")
                .param("repo", repo)
                .param("number", number)
                .query((rs, row) -> detail(rs, results))
                .optional();
    }

    @Override
    public List<ClassificationRef> classifications(Collection<Long> resultIds) {
        if (resultIds.isEmpty()) {
            return List.of(); // "IN ()" isn't valid SQL
        }
        return jdbc.sql("""
                        SELECT t.id, i.number, t.category
                        FROM triage_result t
                        JOIN issue i ON i.id = t.issue_id
                        WHERE t.id IN (:resultIds)
                        """)
                .param("resultIds", resultIds)
                .query((rs, row) -> new ClassificationRef(
                        rs.getLong("id"), rs.getInt("number"), category(rs.getString("category"))))
                .list();
    }

    private static TriagedIssueDetail detail(ResultSet rs, List<Result> results) throws SQLException {
        return new TriagedIssueDetail(
                rs.getInt("number"),
                rs.getString("title"),
                rs.getString("body"),
                rs.getString("html_url"),
                labels(rs.getArray("labels")),
                actualCategory(rs.getArray("labels")),
                results);
    }

    /** When the result was saved, to the second: PostgreSQL keeps microseconds, which nobody reads on a page. */
    private static Instant classifiedAt(ResultSet rs) throws SQLException {
        return rs.getObject("created_at", OffsetDateTime.class).toInstant().truncatedTo(ChronoUnit.SECONDS);
    }

    private static Category category(String name) {
        return name == null ? null : Category.valueOf(name);
    }

    private static Category actualCategory(Array labels) throws SQLException {
        return LabelMapping.groundTruthOf(labels(labels))
                .map(GroundTruth::category)
                .orElse(null);
    }

    /** A PostgreSQL {@code text[]} column as a list. */
    private static List<String> labels(Array labels) throws SQLException {
        return Arrays.asList((String[]) labels.getArray());
    }
}
