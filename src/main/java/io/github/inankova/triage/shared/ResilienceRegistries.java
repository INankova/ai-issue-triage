package io.github.inankova.triage.shared;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.micrometer.tagged.TaggedCircuitBreakerMetrics;
import io.github.resilience4j.micrometer.tagged.TaggedRateLimiterMetrics;
import io.github.resilience4j.micrometer.tagged.TaggedRetryMetrics;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import io.github.resilience4j.retry.RetryRegistry;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The app's Resilience4j registries (ROADMAP P6.5, ADR-0012). A module asks them for its own named circuit breaker, rate
 * limiter or retry, such as {@code github} or {@code llm}, with its own settings. The registries publish the state of
 * each one as {@code resilience4j.*} metrics, and every circuit breaker's changes of state are logged.
 *
 * <p>A registry keeps one instance per name: the first to ask for a name creates it with its settings, and later
 * askers get that same instance.
 */
public record ResilienceRegistries(
        CircuitBreakerRegistry circuitBreakers, RateLimiterRegistry rateLimiters, RetryRegistry retries) {

    private static final Logger log = LoggerFactory.getLogger(ResilienceRegistries.class);

    /** Empty registries whose circuit breakers, rate limiters and retries will publish their metrics to {@code meters}. */
    public static ResilienceRegistries publishingTo(MeterRegistry meters) {
        CircuitBreakerRegistry circuitBreakers = CircuitBreakerRegistry.ofDefaults();
        RateLimiterRegistry rateLimiters = RateLimiterRegistry.ofDefaults();
        RetryRegistry retries = RetryRegistry.ofDefaults();
        TaggedCircuitBreakerMetrics.ofCircuitBreakerRegistry(circuitBreakers).bindTo(meters);
        TaggedRateLimiterMetrics.ofRateLimiterRegistry(rateLimiters).bindTo(meters);
        TaggedRetryMetrics.ofRetryRegistry(retries).bindTo(meters);
        circuitBreakers.getEventPublisher().onEntryAdded(added -> logStateChanges(added.getAddedEntry()));
        return new ResilienceRegistries(circuitBreakers, rateLimiters, retries);
    }

    /** For example "Circuit breaker 'github': CLOSED -> OPEN". */
    private static void logStateChanges(CircuitBreaker circuitBreaker) {
        circuitBreaker
                .getEventPublisher()
                .onStateTransition(event -> log.warn(
                        "Circuit breaker '{}': {} -> {}",
                        event.getCircuitBreakerName(),
                        event.getStateTransition().getFromState(),
                        event.getStateTransition().getToState()));
    }
}
