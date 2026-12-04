package io.github.inankova.triage.similarity.internal;

import io.github.inankova.triage.similarity.DuplicateDecision;
import java.time.Instant;
import java.time.ZoneOffset;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Inserts one row into {@code duplicate_candidate} (migration V10). */
@Component
class DuplicateCandidateWriter {

    private final JdbcClient jdbc;

    DuplicateCandidateWriter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Saves a decision the judge made. The issue and its original are looked up by number in the same statement.
     *
     * @throws IllegalArgumentException for a decision without a model call (no candidates), which has nothing to store
     */
    void save(String repo, DuplicateDecision decision, Instant createdAt) {
        if (decision.callId() == null) {
            throw new IllegalArgumentException(
                    "#" + decision.number() + " was not judged, so there is nothing to store");
        }
        jdbc.sql("""
                        INSERT INTO duplicate_candidate (issue_id, candidates, status, duplicate_of_issue_id, confidence,
                                                         rationale, error, llm_call_id, prompt_version, model, attempts,
                                                         created_at)
                        VALUES ((SELECT id FROM issue WHERE repo = :repo AND number = :number),
                                :candidates, :status,
                                (SELECT id FROM issue WHERE repo = :repo AND number = :duplicateOf),
                                :confidence, :rationale, :error, :callId, :promptVersion, :model, :attempts, :createdAt)
                        """)
                .param("repo", repo)
                .param("number", decision.number())
                .param("candidates", decision.candidates().toArray(new Integer[0])) // becomes a PostgreSQL integer[]
                .param("status", decision.status().name())
                .param("duplicateOf", decision.duplicateOf())
                .param(
                        "confidence",
                        decision.verdict() == null ? null : decision.verdict().confidence())
                .param(
                        "rationale",
                        decision.verdict() == null ? null : decision.verdict().rationale())
                .param("error", decision.error())
                .param("callId", decision.callId())
                .param("promptVersion", decision.promptVersion())
                .param("model", decision.model())
                .param("attempts", decision.attempts())
                .param("createdAt", createdAt.atOffset(ZoneOffset.UTC))
                .update();
    }
}
