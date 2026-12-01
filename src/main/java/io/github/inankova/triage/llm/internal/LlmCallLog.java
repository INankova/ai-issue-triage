package io.github.inankova.triage.llm.internal;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Writes one row to {@code llm_call} per model call: the audit trail and the source of every cost number. */
@Component
class LlmCallLog {

    /** One logged call. {@code error} is {@code null} for a call that worked. */
    record LlmCall(
            String purpose,
            String provider,
            String model,
            String promptVersion,
            int inputTokens,
            int outputTokens,
            BigDecimal costUsd,
            long latencyMs,
            Status status,
            String error,
            Instant createdAt) {}

    enum Status {
        OK,
        ERROR
    }

    private final JdbcClient jdbc;

    LlmCallLog(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Inserts the call and returns its id. */
    long save(LlmCall call) {
        return jdbc.sql("""
                        INSERT INTO llm_call (purpose, provider, model, prompt_version, input_tokens, output_tokens,
                                              cost_usd, latency_ms, status, error, created_at)
                        VALUES (:purpose, :provider, :model, :promptVersion, :inputTokens, :outputTokens,
                                :costUsd, :latencyMs, :status, :error, :createdAt)
                        RETURNING id
                        """)
                .param("purpose", call.purpose())
                .param("provider", call.provider())
                .param("model", call.model())
                .param("promptVersion", call.promptVersion())
                .param("inputTokens", call.inputTokens())
                .param("outputTokens", call.outputTokens())
                .param("costUsd", call.costUsd())
                .param("latencyMs", call.latencyMs())
                .param("status", call.status().name())
                .param("error", call.error())
                // The PostgreSQL driver accepts OffsetDateTime for a timestamptz parameter, but not Instant.
                .param("createdAt", call.createdAt().atOffset(ZoneOffset.UTC))
                .query(Long.class)
                .single();
    }

    /** What all calls that started at or after {@code from} cost together, every purpose and provider included. */
    BigDecimal costSince(Instant from) {
        return jdbc.sql("SELECT coalesce(sum(cost_usd), 0) FROM llm_call WHERE created_at >= :from")
                .param("from", from.atOffset(ZoneOffset.UTC))
                .query(BigDecimal.class)
                .single();
    }
}
