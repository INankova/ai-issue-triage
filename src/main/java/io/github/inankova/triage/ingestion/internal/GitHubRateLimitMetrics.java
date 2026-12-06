package io.github.inankova.triage.ingestion.internal;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import java.util.OptionalLong;
import org.springframework.stereotype.Component;

/**
 * The {@code github.ratelimit.remaining} gauge (DESIGN §15, ROADMAP P8.1): how many requests GitHub still allows until
 * its hourly limit resets, as its last answer said. Spring Boot binds every {@link MeterBinder} bean to the app's
 * registry at startup; the gauge then asks the client each time the metrics are read.
 */
@Component
class GitHubRateLimitMetrics implements MeterBinder {

    private final GitHubClient client;

    GitHubRateLimitMetrics(GitHubClient client) {
        this.client = client;
    }

    @Override
    public void bindTo(MeterRegistry meters) {
        Gauge.builder("github.ratelimit.remaining", client, GitHubRateLimitMetrics::remaining)
                .description("Requests GitHub still allows until its rate limit resets, from its last answer")
                .register(meters);
    }

    /** NaN, "no value", until GitHub has answered: 0 would look like the limit was used up. */
    private static double remaining(GitHubClient client) {
        OptionalLong remaining = client.rateLimitRemaining();
        return remaining.isPresent() ? remaining.getAsLong() : Double.NaN;
    }
}
