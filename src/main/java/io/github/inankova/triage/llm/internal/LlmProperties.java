package io.github.inankova.triage.llm.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Who answers, what they charge and how long to wait, from {@code triage.llm.*}. The {@code local} profile sets Ollama
 * at $0; a hosted provider sets its prices in {@code application-cloud.yml} (P3.9). Commands that never call a model,
 * such as the import, run without a provider profile, so missing values get harmless defaults instead of failing at
 * startup.
 *
 * @param provider written to {@code llm_call.provider}, such as {@code ollama}
 * @param inputPricePerMillion US dollars per million input tokens
 * @param outputPricePerMillion US dollars per million output tokens
 * @param readTimeout how long to wait for a model's answer; much longer than the 30 s the app's other HTTP clients
 *     wait, because a local model on a CPU can take a minute for a long issue (P3.6)
 * @param dailyBudgetUsd the most the model calls of one UTC day may cost; once today's calls reach it, the gateway
 *     refuses further calls (P3.8). {@code null} means no cap. Local models cost $0, so the cap matters once a hosted
 *     provider is on (P3.9)
 */
@ConfigurationProperties("triage.llm")
public record LlmProperties(
        String provider,
        BigDecimal inputPricePerMillion,
        BigDecimal outputPricePerMillion,
        Duration readTimeout,
        BigDecimal dailyBudgetUsd) {

    private static final BigDecimal MILLION = BigDecimal.valueOf(1_000_000);

    static final Duration DEFAULT_READ_TIMEOUT = Duration.ofMinutes(3);

    public LlmProperties {
        provider = provider == null ? "unknown" : provider;
        inputPricePerMillion = inputPricePerMillion == null ? BigDecimal.ZERO : inputPricePerMillion;
        outputPricePerMillion = outputPricePerMillion == null ? BigDecimal.ZERO : outputPricePerMillion;
        readTimeout = readTimeout == null ? DEFAULT_READ_TIMEOUT : readTimeout;
        if (dailyBudgetUsd != null && dailyBudgetUsd.signum() < 0) {
            throw new IllegalArgumentException(
                    "triage.llm.daily-budget-usd must not be negative, was " + dailyBudgetUsd);
        }
    }

    /** {@code inputTokens × inputPrice + outputTokens × outputPrice}, with prices per million tokens (DESIGN §14). */
    BigDecimal cost(int inputTokens, int outputTokens) {
        BigDecimal perMillion = inputPricePerMillion
                .multiply(BigDecimal.valueOf(inputTokens))
                .add(outputPricePerMillion.multiply(BigDecimal.valueOf(outputTokens)));
        // 8 decimals, like the llm_call.cost_usd column: a single cheap call can cost a fraction of a cent.
        return perMillion.divide(MILLION, 8, RoundingMode.HALF_UP);
    }
}
