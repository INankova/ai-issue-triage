package io.github.inankova.triage.llm;

import java.math.BigDecimal;
import java.time.Duration;

/**
 * A model's answer and what it cost.
 *
 * @param callId the id of the row in {@code llm_call}, so a result can point at the call that produced it
 * @param text the answer as the model wrote it; parsing and validating it is the caller's job
 * @param model the exact model that answered, such as {@code llama3.2:latest}
 * @param costUsd 0 for local models
 */
public record LlmResponse(
        long callId,
        String text,
        String model,
        int inputTokens,
        int outputTokens,
        BigDecimal costUsd,
        Duration latency) {}
