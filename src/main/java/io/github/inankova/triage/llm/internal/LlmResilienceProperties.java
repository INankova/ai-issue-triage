package io.github.inankova.triage.llm.internal;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The circuit breaker and the rate limiter around chat calls, from {@code triage.llm.resilience.*} (P6.5, ADR-0012).
 * Every value has a default, so a profile only sets what it changes.
 *
 * @param openFor how long the circuit stays open after repeated failures before one trial call goes through; 1 minute
 *     by default
 * @param requestsPerMinute the most chat calls a minute; {@code null}, the default, means no limit, as with a local
 *     Ollama, which answers one call at a time anyway. A hosted provider sets it below its own limit
 * @param maxWait how long a call may wait for a permit once the minute's calls are used up, before it's refused; 1
 *     minute by default, so a call waits at most for the next minute's permits
 */
@ConfigurationProperties("triage.llm.resilience")
public record LlmResilienceProperties(Duration openFor, Integer requestsPerMinute, Duration maxWait) {

    private static final Duration ONE_MINUTE = Duration.ofMinutes(1);

    public LlmResilienceProperties {
        openFor = openFor == null ? ONE_MINUTE : openFor;
        maxWait = maxWait == null ? ONE_MINUTE : maxWait;
        if (requestsPerMinute != null && requestsPerMinute < 1) {
            throw new IllegalArgumentException(
                    "triage.llm.resilience.requests-per-minute must be at least 1, was " + requestsPerMinute);
        }
    }
}
