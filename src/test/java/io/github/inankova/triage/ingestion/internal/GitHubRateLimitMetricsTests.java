package io.github.inankova.triage.ingestion.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import io.github.inankova.triage.shared.ResilienceRegistries;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.net.URI;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** The {@code github.ratelimit.remaining} gauge (DESIGN §15, ROADMAP P8.1). */
class GitHubRateLimitMetricsTests {

    private final RestClient.Builder builder = RestClient.builder();

    private final MockRestServiceServer github =
            MockRestServiceServer.bindTo(builder).build();

    private final MeterRegistry meters = new SimpleMeterRegistry();

    private final GitHubClient client = new GitHubClient(
            builder,
            new GitHubProperties(URI.create("https://api.github.com"), "test-token"),
            ResilienceRegistries.publishingTo(meters));

    @Test
    void showsWhatGitHubSaidLastAndNothingBeforeItAnswered() {
        new GitHubRateLimitMetrics(client).bindTo(meters);
        assertThat(remaining()).isNaN(); // not known yet, which isn't the same as 0 left

        github.expect(requestTo("https://api.github.com/repos/spring-projects/spring-boot/issues/52951"))
                .andRespond(withSuccess(
                                new ClassPathResource("fixtures/github/issue-52951.json"), MediaType.APPLICATION_JSON)
                        .header("x-ratelimit-remaining", "4321"));
        client.fetchIssue("spring-projects/spring-boot", 52951);

        assertThat(remaining()).isEqualTo(4321);
    }

    private double remaining() {
        return meters.get("github.ratelimit.remaining").gauge().value();
    }
}
