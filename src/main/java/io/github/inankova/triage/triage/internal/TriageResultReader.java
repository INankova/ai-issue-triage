package io.github.inankova.triage.triage.internal;

import io.github.inankova.triage.issues.Category;
import io.github.inankova.triage.triage.SavedTriage;
import io.github.inankova.triage.triage.TriageOutcome.Valid;
import io.github.inankova.triage.triage.TriageResult;
import io.github.inankova.triage.triage.TriageStatus;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Reads saved results back from {@code triage_result}, for the content-hash cache (ROADMAP P3.8). */
@Component
class TriageResultReader {

    private final JdbcClient jdbc;

    TriageResultReader(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * The newest valid result for this issue made from the same content with the same prompt version, if there is
     * one. Invalid output is never reused: it gets another try. A result from another prompt version isn't either,
     * because a new prompt is the point of classifying again.
     */
    Optional<SavedTriage> findReusable(long issueId, String contentHash, String promptVersion) {
        return jdbc.sql("""
                        SELECT id, llm_call_id, model, prompt_version, category, is_regression, confidence, rationale,
                               status, attempts
                        FROM triage_result
                        WHERE issue_id = :issueId AND content_hash = :contentHash AND prompt_version = :promptVersion
                          AND status <> 'INVALID_OUTPUT'
                        ORDER BY id DESC
                        LIMIT 1
                        """)
                .param("issueId", issueId)
                .param("contentHash", contentHash)
                .param("promptVersion", promptVersion)
                .query((rs, row) -> new SavedTriage(
                        rs.getLong("id"),
                        issueId,
                        TriageStatus.valueOf(rs.getString("status")),
                        new Valid(
                                new TriageResult(
                                        Category.valueOf(rs.getString("category")),
                                        rs.getBoolean("is_regression"),
                                        rs.getDouble("confidence"),
                                        rs.getString("rationale")),
                                rs.getLong("llm_call_id"),
                                rs.getString("model"),
                                rs.getString("prompt_version"),
                                rs.getInt("attempts")),
                        true))
                .optional();
    }
}
