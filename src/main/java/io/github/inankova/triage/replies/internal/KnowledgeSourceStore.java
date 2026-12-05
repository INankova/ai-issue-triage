package io.github.inankova.triage.replies.internal;

import io.github.inankova.triage.shared.PostgresText;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Writes and reads {@code knowledge_source} (migration V12) with plain SQL. The queries join the {@code issue} table,
 * which belongs to the issues module, to find the closed issues that are due for a check.
 */
@Component
class KnowledgeSourceStore {

    private final JdbcClient jdbc;

    KnowledgeSourceStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * The ids of the closed issues with comments that were never checked, or were updated on GitHub since their last
     * check, newest issue first. A new comment changes an issue's {@code updated_at}, so it is checked again once a
     * sync has stored the change.
     */
    List<Long> issuesToCheck(String repo) {
        return jdbc.sql("""
                        SELECT i.id
                        FROM issue i
                        LEFT JOIN knowledge_source source ON source.issue_id = i.id
                        WHERE i.repo = :repo
                          AND i.state = 'CLOSED'
                          AND i.comments_count > 0
                          AND (source.checked_at IS NULL OR source.checked_at < i.updated_at)
                        ORDER BY i.number DESC
                        """).param("repo", repo).query(Long.class).list();
    }

    /**
     * Records the check of an issue, replacing an earlier one.
     *
     * @param answer what the maintainers answered, or null if nothing, which keeps the issue out of the search
     */
    void save(long issueId, String answer, Instant checkedAt) {
        jdbc.sql("""
                        INSERT INTO knowledge_source (issue_id, answer, checked_at)
                        VALUES (:issueId, :answer, :checkedAt)
                        ON CONFLICT (issue_id) DO UPDATE SET
                            answer     = EXCLUDED.answer,
                            checked_at = EXCLUDED.checked_at
                        """)
                .param("issueId", issueId)
                .param("answer", PostgresText.withoutNul(answer))
                .param("checkedAt", checkedAt.atOffset(ZoneOffset.UTC))
                .update();
    }

    /** How many issues of a repository have an answer, so the search can find them. */
    int countSources(String repo) {
        return jdbc.sql("""
                        SELECT count(*)
                        FROM knowledge_source source
                        JOIN issue i ON i.id = source.issue_id
                        WHERE i.repo = :repo AND source.answer IS NOT NULL
                        """).param("repo", repo).query(Integer.class).single();
    }
}
