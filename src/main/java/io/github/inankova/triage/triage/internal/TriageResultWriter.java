package io.github.inankova.triage.triage.internal;

import io.github.inankova.triage.triage.TriageOutcome;
import io.github.inankova.triage.triage.TriageOutcome.InvalidOutput;
import io.github.inankova.triage.triage.TriageOutcome.Valid;
import io.github.inankova.triage.triage.TriageResult;
import io.github.inankova.triage.triage.TriageStatus;
import java.time.Instant;
import java.time.ZoneOffset;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Inserts one row into {@code triage_result} (migration V5). */
@Component
class TriageResultWriter {

    private final JdbcClient jdbc;

    TriageResultWriter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Saves the outcome for an issue and returns the new row's id.
     *
     * @param contentHash the issue's content hash when it was classified, so an unchanged issue can reuse the result
     */
    long save(long issueId, String contentHash, TriageOutcome outcome, TriageStatus status, Instant createdAt) {
        // A valid outcome fills the answer fields; an invalid one only the error.
        TriageResult result = outcome instanceof Valid valid ? valid.result() : null;
        String error = outcome instanceof InvalidOutput invalid ? invalid.error() : null;
        return jdbc.sql("""
                        INSERT INTO triage_result (issue_id, content_hash, llm_call_id, prompt_version, model,
                                                   category, is_regression, confidence, rationale, status, error,
                                                   attempts, created_at)
                        VALUES (:issueId, :contentHash, :llmCallId, :promptVersion, :model,
                                :category, :regression, :confidence, :rationale, :status, :error,
                                :attempts, :createdAt)
                        RETURNING id
                        """)
                .param("issueId", issueId)
                .param("contentHash", contentHash)
                .param("llmCallId", outcome.callId())
                .param("promptVersion", outcome.promptVersion())
                .param("model", outcome.model())
                .param("category", result == null ? null : result.category().name())
                .param("regression", result == null ? null : result.regression())
                .param("confidence", result == null ? null : result.confidence())
                .param("rationale", result == null ? null : result.rationale())
                .param("status", status.name())
                .param("error", error)
                .param("attempts", outcome.attempts())
                .param("createdAt", createdAt.atOffset(ZoneOffset.UTC))
                .query(Long.class)
                .single();
    }
}
