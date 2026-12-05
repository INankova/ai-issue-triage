package io.github.inankova.triage.ingestion.internal;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.github.tomakehurst.wiremock.WireMockServer;
import io.github.inankova.triage.shared.ResilienceRegistries;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import io.github.resilience4j.ratelimiter.RequestNotPermitted;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/**
 * The circuit breaker and the rate limiter around each GitHub request (ROADMAP P6.5, ADR-0012), tested by injecting
 * faults: server errors, a server that hangs, and a used-up rate limit. Most tests mock the server; the timeout test
 * runs a real one (WireMock), because only a real socket can time out.
 */
class GitHubClientResilienceTests {

    private static final Instant NOW = Instant.parse("2026-12-05T09:00:00Z");

    private static final String REPO = "spring-projects/spring-boot";

    private static final int NUMBER = 52951;

    private static final String ISSUE = "https://api.github.com/repos/spring-projects/spring-boot/issues/52951";

    private final RestClient.Builder builder = RestClient.builder();

    private final MockRestServiceServer github =
            MockRestServiceServer.bindTo(builder).build();

    private final MutableClock clock = new MutableClock(NOW);

    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();

    private final ResilienceRegistries resilience = ResilienceRegistries.publishingTo(meters);

    @Test
    void opensTheCircuitAfterRepeatedServerErrorsAndStopsSendingRequests() {
        github.expect(times(5), requestTo(ISSUE)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        GitHubClient client = client(builder, URI.create("https://api.github.com"));

        // The first fetch makes three attempts, all 503. The second makes two more: five failures out of five
        // requests open the circuit, so its third attempt is refused without a request, and so is the next fetch.
        assertThatThrownBy(() -> client.fetchIssue(REPO, NUMBER)).isInstanceOf(GitHubApiException.class);
        assertThatThrownBy(() -> client.fetchIssue(REPO, NUMBER)).isInstanceOf(CallNotPermittedException.class);
        assertThatThrownBy(() -> client.fetchIssue(REPO, NUMBER)).isInstanceOf(CallNotPermittedException.class);

        github.verify(); // five requests and no more
        assertThat(circuitState("open")).isEqualTo(1);
    }

    @Test
    void sendsOneTrialRequestAfterAMinuteAndClosesWhenGitHubAnswers() {
        github.expect(times(5), requestTo(ISSUE)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        github.expect(times(2), requestTo(ISSUE))
                .andRespond(withSuccess(fixture("issue-52951.json"), MediaType.APPLICATION_JSON));
        GitHubClient client = client(builder, URI.create("https://api.github.com"));
        openTheCircuit(client);
        assertThatThrownBy(() -> client.fetchIssue(REPO, NUMBER)).isInstanceOf(CallNotPermittedException.class);

        clock.advance(Duration.ofSeconds(61)); // past the open time of a minute

        assertThat(client.fetchIssue(REPO, NUMBER).number()).isEqualTo(NUMBER); // the trial request
        assertThat(client.fetchIssue(REPO, NUMBER).number()).isEqualTo(NUMBER); // the circuit is closed again
        github.verify();
        assertThat(circuitState("closed")).isEqualTo(1);
    }

    @Test
    void doesNotCountAnAnswerSuchAsNotFoundAsAFailure() {
        // A missing issue is GitHub answering, not GitHub being down: seven 404s, seven requests, the circuit closed.
        github.expect(times(7), requestTo(ISSUE))
                .andRespond(withStatus(HttpStatus.NOT_FOUND)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"message\": \"Not Found\"}"));
        GitHubClient client = client(builder, URI.create("https://api.github.com"));

        for (int fetch = 1; fetch <= 7; fetch++) {
            assertThatThrownBy(() -> client.fetchIssue(REPO, NUMBER))
                    .isInstanceOfSatisfying(
                            GitHubApiException.class,
                            e -> assertThat(e.status()).isEqualTo(404));
        }

        github.verify();
        assertThat(circuitState("closed")).isEqualTo(1);
    }

    @Test
    void aGitHubThatHangsTimesOutIsRetriedAndThenTheCircuitOpens() {
        WireMockServer hungGitHub = new WireMockServer(wireMockConfig().dynamicPort());
        hungGitHub.start();
        try {
            String path = "/repos/spring-projects/spring-boot/issues/52951";
            hungGitHub.stubFor(get(urlPathEqualTo(path)).willReturn(okJson("{}").withFixedDelay(2_000)));
            // What spring.http.clients.read-timeout gives the app's RestClient.Builder, only shorter.
            RestClient.Builder withReadTimeout = RestClient.builder()
                    .requestFactory(ClientHttpRequestFactoryBuilder.detect()
                            .build(HttpClientSettings.defaults()
                                    .withTimeouts(Duration.ofSeconds(1), Duration.ofMillis(200))));
            GitHubClient client = client(withReadTimeout, URI.create(hungGitHub.baseUrl()));

            // Each request fails at the read timeout instead of hanging. A timeout is worth retrying, so the first
            // fetch makes three attempts; two more in the second fetch open the circuit.
            assertThatThrownBy(() -> client.fetchIssue(REPO, NUMBER)).isInstanceOf(ResourceAccessException.class);
            assertThatThrownBy(() -> client.fetchIssue(REPO, NUMBER)).isInstanceOf(CallNotPermittedException.class);

            hungGitHub.verify(5, getRequestedFor(urlPathEqualTo(path)));
        } finally {
            hungGitHub.stop();
        }
    }

    @Test
    void takesOneRateLimitPermitPerRequestAndRefusesARequestWithoutOne() {
        // The registry keeps one rate limiter per name, and the first to ask for a name decides its settings. Asking
        // first for a strict "github" limiter (two requests, then none for an hour, no waiting) makes the client
        // use it instead of its own ten a second.
        resilience
                .rateLimiters()
                .rateLimiter(
                        "github",
                        RateLimiterConfig.custom()
                                .limitForPeriod(2)
                                .limitRefreshPeriod(Duration.ofHours(1))
                                .timeoutDuration(Duration.ZERO)
                                .build());
        github.expect(requestTo(ISSUE)).andRespond(withStatus(HttpStatus.BAD_GATEWAY));
        github.expect(requestTo(ISSUE))
                .andRespond(withSuccess(fixture("issue-52951.json"), MediaType.APPLICATION_JSON));
        GitHubClient client = client(builder, URI.create("https://api.github.com"));

        // A 502 and its retry: two requests, so both permits.
        assertThat(client.fetchIssue(REPO, NUMBER).number()).isEqualTo(NUMBER);

        assertThatThrownBy(() -> client.fetchIssue(REPO, NUMBER)).isInstanceOf(RequestNotPermitted.class);
        github.verify(); // the third request was never sent
        assertThat(meters.get("resilience4j.ratelimiter.available.permissions")
                        .tags("name", "github")
                        .gauge()
                        .value())
                .isZero();
        assertThat(meters.get("resilience4j.retry.calls")
                        .tags("name", "github", "kind", "successful_with_retry")
                        .functionCounter()
                        .count())
                .isEqualTo(1);
        assertThat(circuitState("closed")).isEqualTo(1); // a request that was never sent says nothing about GitHub
    }

    /** Two fetches against a GitHub answering 503: five failed requests, which open the circuit. */
    private static void openTheCircuit(GitHubClient client) {
        assertThatThrownBy(() -> client.fetchIssue(REPO, NUMBER)).isInstanceOf(GitHubApiException.class);
        assertThatThrownBy(() -> client.fetchIssue(REPO, NUMBER)).isInstanceOf(CallNotPermittedException.class);
    }

    /** A client on the test clock, whose rate-limit waits take no time and whose retries wait a millisecond. */
    private GitHubClient client(RestClient.Builder builder, URI baseUrl) {
        return new GitHubClient(
                builder,
                new GitHubProperties(baseUrl, "test-token"),
                resilience,
                clock,
                duration -> {},
                Duration.ofMillis(1));
    }

    /** 1 if the "github" circuit is in this state, otherwise 0, as the metric reports it. */
    private double circuitState(String state) {
        return meters.get("resilience4j.circuitbreaker.state")
                .tags("name", "github", "state", state)
                .gauge()
                .value();
    }

    private static ClassPathResource fixture(String name) {
        return new ClassPathResource("fixtures/github/" + name);
    }

    /** A clock that only moves when a test moves it. */
    private static final class MutableClock extends Clock {

        private Instant now;

        MutableClock(Instant start) {
            this.now = start;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
