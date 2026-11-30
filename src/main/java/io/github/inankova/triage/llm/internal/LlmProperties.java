package io.github.inankova.triage.llm.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Who answers and what they charge, from {@code triage.llm.*}. The {@code local} profile sets Ollama at $0; a hosted
 * provider sets its prices in {@code application-cloud.yml} (P3.9). Commands that never call a model, such as the
 * import, run without a provider profile, so missing values get harmless defaults instead of failing at startup.
 *
 * @param provider written to {@code llm_call.provider}, such as {@code ollama}
 * @param inputPricePerMillion US dollars per million input tokens
 * @param outputPricePerMillion US dollars per million output tokens
 */
@ConfigurationProperties("triage.llm")
public record LlmProperties(String provider, BigDecimal inputPricePerMillion, BigDecimal outputPricePerMillion) {

    private static final BigDecimal MILLION = BigDecimal.valueOf(1_000_000);

    public LlmProperties {
        provider = provider == null ? "unknown" : provider;
        inputPricePerMillion = inputPricePerMillion == null ? BigDecimal.ZERO : inputPricePerMillion;
        outputPricePerMillion = outputPricePerMillion == null ? BigDecimal.ZERO : outputPricePerMillion;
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
