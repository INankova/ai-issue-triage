package io.github.inankova.triage.llm.internal;

import io.github.inankova.triage.llm.LlmUnavailableException;
import io.github.inankova.triage.shared.ResilienceRegistries;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig.SlidingWindowType;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

/**
 * The circuit breaker and the optional rate limiter around chat calls (P6.5, ADR-0012).
 *
 * <ul>
 *   <li>Circuit breaker {@code llm}: it judges the last 10 calls once there are at least 5, and opens when half of them
 *       or more failed. While open it refuses calls at once, so a stopped or stuck model costs nothing instead of a
 *       read timeout per call. After {@code open-for} it lets one trial call through: if that call succeeds the
 *       circuit closes, otherwise it opens again.
 *   <li>Rate limiter {@code llm}: {@code requests-per-minute} calls a minute at most. A call over the limit waits for
 *       the next minute's permits, up to {@code max-wait}, and is refused if none come in time.
 * </ul>
 *
 * <p>The gateway asks for permission before a call and reports how the call went afterwards. Doing it in three steps
 * instead of wrapping the call keeps the time spent waiting for a permit out of the call's logged latency.
 *
 * <p>Embedding calls aren't guarded: the embedding model runs in this process (DESIGN §9), so there is no remote service
 * to protect or to wait for.
 */
@Component
class LlmResilience {

    private static final String NAME = "llm";

    private final CircuitBreaker circuitBreaker;

    /** {@code null} when no {@code requests-per-minute} is set. */
    private final RateLimiter rateLimiter;

    private final LlmResilienceProperties properties;

    LlmResilience(LlmResilienceProperties properties, LlmProperties llm, ResilienceRegistries registries, Clock clock) {
        this.properties = properties;
        this.circuitBreaker = registries
                .circuitBreakers()
                .circuitBreaker(
                        NAME,
                        CircuitBreakerConfig.custom()
                                .slidingWindow(10, 5, SlidingWindowType.COUNT_BASED)
                                .failureRateThreshold(50)
                                // Slow calls don't open the circuit: a local model on a CPU can take a minute for a
                                // long issue. A call that hangs fails at the read timeout, and failures do count.
                                .slowCallDurationThreshold(llm.readTimeout())
                                .waitDurationInOpenState(properties.openFor())
                                .permittedNumberOfCallsInHalfOpenState(1)
                                .clock(clock)
                                .build());
        this.rateLimiter = properties.requestsPerMinute() == null
                ? null
                : registries
                        .rateLimiters()
                        .rateLimiter(
                                NAME,
                                RateLimiterConfig.custom()
                                        .limitForPeriod(properties.requestsPerMinute())
                                        .limitRefreshPeriod(Duration.ofMinutes(1))
                                        .timeoutDuration(properties.maxWait())
                                        .build());
    }

    /**
     * Asks the circuit breaker, then the rate limiter, for permission to call the model. Asking the breaker first means
     * an open circuit refuses at once instead of after a wait for a permit.
     *
     * @throws LlmUnavailableException if either refuses; the call must not be made then
     */
    void acquirePermission() {
        if (!circuitBreaker.tryAcquirePermission()) {
            throw new LlmUnavailableException("The LLM circuit breaker is open after repeated failures; it lets a "
                    + "trial call through " + properties.openFor().toSeconds() + " s after it opened");
        }
        if (rateLimiter != null && !rateLimiter.acquirePermission()) {
            // The call won't be made, so it must count neither for nor against the model. In the half-open state this
            // also frees the one trial call for the next caller.
            circuitBreaker.releasePermission();
            throw new LlmUnavailableException("No LLM rate limit permit within "
                    + properties.maxWait().toSeconds() + " s (" + properties.requestsPerMinute()
                    + " calls a minute)");
        }
    }

    /** The model answered: a success for the circuit breaker. */
    void onSuccess(long latencyMs) {
        circuitBreaker.onSuccess(latencyMs, TimeUnit.MILLISECONDS);
    }

    /** The call failed, for example with a refused connection, a timeout or an error status: a failure. */
    void onError(long latencyMs, Throwable error) {
        circuitBreaker.onError(latencyMs, TimeUnit.MILLISECONDS, error);
    }
}
