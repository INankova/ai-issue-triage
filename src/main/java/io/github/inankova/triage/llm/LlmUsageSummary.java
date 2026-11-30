package io.github.inankova.triage.llm;

import java.math.BigDecimal;

/**
 * What a batch of model calls used, read from {@code llm_call} (EVALUATION §3.3): measured, never estimated.
 *
 * @param models the models that answered, comma-separated, such as {@code llama3.2}; empty when there were no calls
 * @param calls every logged call, retries and failures included
 * @param failed calls that ended with an error, such as a timeout
 * @param p50LatencyMs the median latency per call; 0 when there were no calls
 * @param p95LatencyMs the latency that 95% of calls stayed under; 0 when there were no calls
 */
public record LlmUsageSummary(
        String models,
        long calls,
        long failed,
        long inputTokens,
        long outputTokens,
        BigDecimal costUsd,
        double p50LatencyMs,
        double p95LatencyMs) {}
