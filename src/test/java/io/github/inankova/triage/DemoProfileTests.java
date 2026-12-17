package io.github.inankova.triage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;

import io.github.inankova.triage.llm.LlmGateway;
import io.github.inankova.triage.llm.LlmRequest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * The public demo (ROADMAP P8.4, DESIGN §17): read-only, with results computed earlier, and no model at all.
 *
 * <p>The test reads only {@code src/main/resources}, as the deployed app does. {@code spring.config.location} leaves
 * out the test settings in {@code classpath:/config/}, which turn off the workers and the embedding model for every
 * other test and would hide a line missing from {@code application-demo.yml}.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(
        properties = {
            "spring.config.location=classpath:/",
            // As if someone had set them on the demo host. The demo must ignore every one.
            "TRIAGE_REVIEWER_PASSWORD=test-only-password",
            "TRIAGE_WEBHOOK_SECRET=test-only-secret",
            "GITHUB_TOKEN=test-only-token",
            "TRIAGE_SYNC_ENABLED=true",
            // The port the host asks the app to listen on.
            "PORT=10000"
        })
@ActiveProfiles("demo")
@AutoConfigureMockMvc
class DemoProfileTests {

    private final MockMvcTester mvc;

    DemoProfileTests(@Autowired MockMvcTester mvc) {
        this.mvc = mvc;
    }

    @Test
    void hasNoModelSoEveryModelCallIsRefused(@Autowired ApplicationContext context, @Autowired LlmGateway gateway) {
        // Checked first, so the calls below could never reach a real model.
        assertThat(context.getBeanNamesForType(ChatModel.class)).isEmpty();
        assertThat(context.getBeanNamesForType(EmbeddingModel.class)).isEmpty();

        assertThatExceptionOfType(IllegalStateException.class)
                .isThrownBy(() -> gateway.chat(new LlmRequest("smoke", null, "", "Reply with the word pong.")));
        assertThatExceptionOfType(IllegalStateException.class)
                .isThrownBy(() -> gateway.embed("embedding", List.of("pong")));
    }

    @Test
    void schedulesNothing(@Autowired ObjectProvider<ScheduledTaskHolder> schedulers) {
        // No job workers, no queue metrics and no sync: nothing runs in the background.
        assertThat(schedulers.stream().flatMap(scheduler -> scheduler.getScheduledTasks().stream()))
                .isEmpty();
    }

    @Test
    void ignoresTheSecretsThatWouldLetItChangeAnything(@Autowired Environment environment) {
        assertThat(environment.getProperty("triage.security.reviewer.password")).isEmpty();
        assertThat(environment.getProperty("triage.webhook.secret")).isEmpty();
        assertThat(environment.getProperty("triage.github.token")).isEmpty();
        assertThat(environment.getProperty("triage.sync.enabled", Boolean.class))
                .isFalse();
    }

    @Test
    void documentsTheApiButNotTheWebhook() {
        // The demo has no webhook secret and changes nothing, so its API docs leave the webhook out (P8.9).
        assertThat(mvc.get().uri("/v3/api-docs").exchange())
                .bodyJson()
                .extractingPath("$.paths")
                .asMap()
                .containsKey("/api/issues")
                .doesNotContainKey("/webhooks/github");
    }

    @Test
    void letsNobodySignIn() {
        MvcTestResult answer = mvc.post()
                .uri("/login")
                .with(csrf())
                .param("username", "reviewer")
                .param("password", "test-only-password")
                .exchange();

        assertThat(answer.getResponse().getRedirectedUrl()).endsWith("/login?error");
        assertThat(answer).matches(unauthenticated());
    }

    @Test
    void saysItIsAReadOnlyDemoAndOffersNoSignIn() {
        assertThat(mvc.get().uri("/issues").exchange())
                .hasStatusOk()
                .bodyText()
                .contains("Read-only demo")
                .doesNotContain("Sign in");
    }

    @Test
    void limitsRequests(@Autowired Environment environment) {
        // How the limit behaves is tested in RateLimitFilterTests and DemoConfigurationTests; here only that it is on.
        assertThat(environment.getProperty("triage.demo.requests-per-second", Integer.class))
                .isPositive();
    }

    @Test
    void asksCrawlersToStayAway() {
        assertThat(mvc.get().uri("/robots.txt").exchange())
                .hasStatusOk()
                .bodyText()
                .contains("Disallow: /");
    }

    @Test
    void showsTheHealthButNotTheMetrics() {
        assertThat(mvc.get().uri("/actuator/health").exchange()).hasStatusOk();
        assertThat(mvc.get().uri("/actuator/metrics").exchange()).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void listensOnThePortTheHostGives(@Autowired Environment environment) {
        assertThat(environment.getProperty("server.port")).isEqualTo("10000");
    }
}
