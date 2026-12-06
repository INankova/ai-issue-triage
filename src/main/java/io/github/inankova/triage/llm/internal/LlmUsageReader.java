package io.github.inankova.triage.llm.internal;

import io.github.inankova.triage.llm.DailyUsage;
import io.github.inankova.triage.llm.LlmUsage;
import io.github.inankova.triage.llm.LlmUsageSummary;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Sums up {@code llm_call} rows in SQL. {@code percentile_cont} interpolates between the two middle values, the way a
 * statistics textbook defines the median; with no rows it gives {@code NULL}, which becomes 0.
 */
@Component
class LlmUsageReader implements LlmUsage {

    private final JdbcClient jdbc;

    LlmUsageReader(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<DailyUsage> perDay(int days) {
        // The days count back from the newest call, not from today: the demo's data stops on the day its snapshot was
        // taken (P8.6). With no calls there is nothing to list.
        Optional<OffsetDateTime> newest = jdbc.sql("SELECT created_at FROM llm_call ORDER BY created_at DESC LIMIT 1")
                .query(OffsetDateTime.class)
                .optional();
        if (newest.isEmpty()) {
            return List.of();
        }
        LocalDate lastDay = newest.get().atZoneSameInstant(ZoneOffset.UTC).toLocalDate();
        Instant from = lastDay.minusDays(days - 1L).atStartOfDay(ZoneOffset.UTC).toInstant();
        // "AT TIME ZONE 'UTC'" turns the timestamp into UTC wall-clock time, so a call belongs to its UTC day whatever
        // the database's own time zone is.
        return jdbc.sql("""
                        SELECT (created_at AT TIME ZONE 'UTC')::date          AS day,
                               count(*)                                      AS calls,
                               count(*) FILTER (WHERE status = 'ERROR')      AS failed,
                               sum(input_tokens)                             AS input_tokens,
                               sum(output_tokens)                            AS output_tokens,
                               sum(cost_usd)                                 AS cost_usd
                        FROM llm_call
                        WHERE created_at >= :from
                        GROUP BY day
                        ORDER BY day DESC
                        """)
                .param("from", from.atOffset(ZoneOffset.UTC))
                .query((rs, row) -> new DailyUsage(
                        rs.getObject("day", LocalDate.class),
                        rs.getLong("calls"),
                        rs.getLong("failed"),
                        rs.getLong("input_tokens"),
                        rs.getLong("output_tokens"),
                        rs.getBigDecimal("cost_usd")))
                .list();
    }

    @Override
    public LlmUsageSummary summarize(String purpose, Instant from, Instant to) {
        return jdbc.sql("""
                        SELECT coalesce(string_agg(DISTINCT model, ', ' ORDER BY model), '') AS models,
                               count(*)                                              AS calls,
                               count(*) FILTER (WHERE status = 'ERROR')              AS failed,
                               coalesce(sum(input_tokens), 0)                        AS input_tokens,
                               coalesce(sum(output_tokens), 0)                       AS output_tokens,
                               coalesce(sum(cost_usd), 0)                            AS cost_usd,
                               coalesce(percentile_cont(0.5) WITHIN GROUP (ORDER BY latency_ms), 0)  AS p50,
                               coalesce(percentile_cont(0.95) WITHIN GROUP (ORDER BY latency_ms), 0) AS p95
                        FROM llm_call
                        WHERE purpose = :purpose AND created_at >= :from AND created_at < :to
                        """)
                .param("purpose", purpose)
                .param("from", from.atOffset(ZoneOffset.UTC))
                .param("to", to.atOffset(ZoneOffset.UTC))
                .query((rs, row) -> new LlmUsageSummary(
                        rs.getString("models"),
                        rs.getLong("calls"),
                        rs.getLong("failed"),
                        rs.getLong("input_tokens"),
                        rs.getLong("output_tokens"),
                        rs.getBigDecimal("cost_usd"),
                        rs.getDouble("p50"),
                        rs.getDouble("p95")))
                .single();
    }
}
