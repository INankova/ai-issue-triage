package io.github.inankova.triage.llm.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import io.github.inankova.triage.TestcontainersConfiguration;
import io.github.inankova.triage.llm.DailyUsage;
import io.github.inankova.triage.llm.LlmUsageSummary;
import io.github.inankova.triage.llm.internal.LlmCallLog.LlmCall;
import io.github.inankova.triage.llm.internal.LlmCallLog.Status;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Summing up the logged calls: for one purpose and time window, for eval reports (EVALUATION §3.3, P3.6), and per day,
 * for the dashboard (P4.4).
 */
@DataJpaTest
@Import(TestcontainersConfiguration.class)
class LlmUsageReaderTests {

    private static final Instant FROM = Instant.parse("2026-11-30T10:00:00Z");

    private static final Instant TO = Instant.parse("2026-11-30T11:00:00Z");

    private final LlmCallLog callLog;

    private final LlmUsageReader usage;

    /** "Now" for the per-day sums: Thursday 3 December 2026, 15:00 UTC. */
    private static final Instant NOW = Instant.parse("2026-12-03T15:00:00Z");

    LlmUsageReaderTests(@Autowired JdbcClient jdbc) {
        this.callLog = new LlmCallLog(jdbc);
        this.usage = new LlmUsageReader(jdbc, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void sumsUpEachOfTheLastDaysNewestDayFirst() {
        // The last 3 days are 1, 2 and 3 December (UTC). Every purpose counts: the dashboard shows all spending.
        saveAt("2026-11-30T23:59:59Z", "triage", Status.OK, "1"); // the day before: left out
        saveAt("2026-12-01T00:00:00Z", "triage", Status.OK, "0.001");
        saveAt("2026-12-01T10:00:00Z", "triage", Status.ERROR, "0");
        saveAt("2026-12-01T23:30:00Z", "smoke", Status.OK, "0.002"); // still 1 December in UTC
        saveAt("2026-12-03T09:00:00Z", "triage", Status.OK, "0.004");
        // Nothing on 2 December: a day without calls isn't listed.

        // Costs keep cost_usd's eight decimals, so equals() compares them exactly.
        assertThat(usage.perDay(3))
                .containsExactly(
                        new DailyUsage(LocalDate.parse("2026-12-03"), 1, 0, 100, 10, new BigDecimal("0.00400000")),
                        new DailyUsage(LocalDate.parse("2026-12-01"), 3, 1, 300, 30, new BigDecimal("0.00300000")));
    }

    @Test
    void listsNoDaysWhenThereWereNoCalls() {
        assertThat(usage.perDay(14)).isEmpty();
    }

    private void saveAt(String instant, String purpose, Status status, String cost) {
        callLog.save(new LlmCall(
                purpose,
                "ollama",
                "llama3.2",
                "v1",
                100,
                10,
                new BigDecimal(cost),
                1000,
                status,
                status == Status.OK ? null : "timeout",
                Instant.parse(instant)));
    }

    @Test
    void summarizesTheCallsOfOnePurposeInTheWindow() {
        // Four triage calls in the window, one of them failed; latencies 1, 2, 3 and 5 seconds.
        save("triage", "10:00:00", 1000, Status.OK, "0.001");
        save("triage", "10:05:00", 2000, Status.ERROR, "0");
        save("triage", "10:10:00", 3000, Status.OK, "0.002");
        save("triage", "10:59:59", 5000, Status.OK, "0.003");
        // Left out: before the window, at its end, and another purpose.
        save("triage", "09:59:59", 9000, Status.OK, "1");
        save("triage", "11:00:00", 9000, Status.OK, "1");
        save("smoke", "10:30:00", 9000, Status.OK, "1");

        LlmUsageSummary summary = usage.summarize("triage", FROM, TO);

        assertThat(summary.models()).isEqualTo("llama3.2");
        assertThat(summary.calls()).isEqualTo(4);
        assertThat(summary.failed()).isEqualTo(1);
        assertThat(summary.inputTokens()).isEqualTo(400); // 100 per call
        assertThat(summary.outputTokens()).isEqualTo(40);
        assertThat(summary.costUsd()).isEqualByComparingTo("0.006");
        // percentile_cont interpolates: the median of 1, 2, 3, 5 s is 2.5 s; p95 is 3 + 0.85 × (5 - 3) = 4.7 s.
        assertThat(summary.p50LatencyMs()).isCloseTo(2500, within(1e-6));
        assertThat(summary.p95LatencyMs()).isCloseTo(4700, within(1e-6));
    }

    @Test
    void givesZerosWhenThereWereNoCalls() {
        assertThat(usage.summarize("triage", FROM, TO))
                .isEqualTo(new LlmUsageSummary("", 0, 0, 0, 0, new BigDecimal("0"), 0, 0));
    }

    private void save(String purpose, String time, long latencyMs, Status status, String cost) {
        callLog.save(new LlmCall(
                purpose,
                "ollama",
                "llama3.2",
                "v1",
                status == Status.OK ? 100 : 100,
                10,
                new BigDecimal(cost),
                latencyMs,
                status,
                status == Status.OK ? null : "timeout",
                Instant.parse("2026-11-30T" + time + "Z")));
    }
}
