package io.github.inankova.triage.review.internal;

import io.github.inankova.triage.issues.Category;
import io.github.inankova.triage.review.Decision;
import io.github.inankova.triage.review.ReviewAgreement;
import io.github.inankova.triage.review.ReviewDecision;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Writes and reads {@code review_decision} (migration V7) with plain SQL. */
@Component
class ReviewDecisionStore {

    private final JdbcClient jdbc;

    ReviewDecisionStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Saves a decision, unless the classification already has one.
     *
     * @return the saved decision, or empty when one was there already; that one is kept
     */
    Optional<ReviewDecision> save(
            long triageResultId, Decision decision, Category correctedCategory, Instant decidedAt) {
        // ON CONFLICT DO NOTHING inserts nothing when the UNIQUE triage_result_id is taken, so RETURNING gives no row.
        // Two clicks at the same moment can't both win, because the database decides.
        return jdbc.sql("""
                        INSERT INTO review_decision (triage_result_id, decision, corrected_category, created_at)
                        VALUES (:triageResultId, :decision, :correctedCategory, :decidedAt)
                        ON CONFLICT (triage_result_id) DO NOTHING
                        RETURNING id, triage_result_id, decision, corrected_category, created_at
                        """)
                .param("triageResultId", triageResultId)
                .param("decision", decision.name())
                .param("correctedCategory", correctedCategory == null ? null : correctedCategory.name())
                .param("decidedAt", decidedAt.atOffset(ZoneOffset.UTC))
                .query((rs, row) -> decision(rs))
                .optional();
    }

    Optional<ReviewDecision> find(long triageResultId) {
        return jdbc.sql("""
                        SELECT id, triage_result_id, decision, corrected_category, created_at
                        FROM review_decision
                        WHERE triage_result_id = :triageResultId
                        """)
                .param("triageResultId", triageResultId)
                .query((rs, row) -> decision(rs))
                .optional();
    }

    /** Which of these classifications have a decision (P4.3). */
    Set<Long> decided(Collection<Long> triageResultIds) {
        if (triageResultIds.isEmpty()) {
            return Set.of(); // "IN ()" isn't valid SQL
        }
        // JdbcClient expands a collection parameter into "IN (?, ?, …)", one placeholder per id.
        return Set.copyOf(
                jdbc.sql("SELECT triage_result_id FROM review_decision WHERE triage_result_id IN (:triageResultIds)")
                        .param("triageResultIds", triageResultIds)
                        .query(Long.class)
                        .list());
    }

    /** Every decision, in the order they were made (P4.6). */
    List<ReviewDecision> findAll() {
        return jdbc.sql("""
                        SELECT id, triage_result_id, decision, corrected_category, created_at
                        FROM review_decision
                        ORDER BY id
                        """).query((rs, row) -> decision(rs)).list();
    }

    /** How many decisions accepted and how many corrected the model's category (P4.4). */
    ReviewAgreement agreement() {
        return jdbc.sql("""
                        SELECT count(*) FILTER (WHERE decision = 'ACCEPT')  AS accepted,
                               count(*) FILTER (WHERE decision = 'CORRECT') AS corrected
                        FROM review_decision
                        """)
                .query((rs, row) -> new ReviewAgreement(rs.getLong("accepted"), rs.getLong("corrected")))
                .single();
    }

    private static ReviewDecision decision(ResultSet rs) throws SQLException {
        String corrected = rs.getString("corrected_category");
        return new ReviewDecision(
                rs.getLong("id"),
                rs.getLong("triage_result_id"),
                Decision.valueOf(rs.getString("decision")),
                corrected == null ? null : Category.valueOf(corrected),
                rs.getObject("created_at", OffsetDateTime.class).toInstant());
    }
}
