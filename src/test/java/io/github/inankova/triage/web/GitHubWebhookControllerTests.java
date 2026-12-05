package io.github.inankova.triage.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.AdditionalMatchers.aryEq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import io.github.inankova.triage.ingestion.GitHubWebhooks;
import io.github.inankova.triage.ingestion.WebhookOutcome;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/**
 * The HTTP side of the GitHub webhook (ROADMAP P6.4): GitHub can neither sign in nor send a CSRF token, so the
 * endpoint is open to anonymous POSTs, and the signature check in {@link GitHubWebhooks} decides instead.
 */
@WebMvcTest(GitHubWebhookController.class)
@Import(SecurityConfiguration.class)
class GitHubWebhookControllerTests {

    private static final byte[] BODY = "{\"action\": \"opened\"}\n".getBytes(StandardCharsets.UTF_8);

    private final MockMvcTester mvc;

    @MockitoBean
    private GitHubWebhooks webhooks;

    GitHubWebhookControllerTests(@Autowired MockMvcTester mvc) {
        this.mvc = mvc;
    }

    @Test
    void passesTheHeadersAndTheExactBodyOnWithoutSignInOrCsrfToken() {
        given(webhooks.receive(any(), any(), any(), any())).willReturn(WebhookOutcome.QUEUED);

        assertThat(mvc.post()
                        .uri("/webhooks/github")
                        .header("X-GitHub-Event", "issues")
                        .header("X-GitHub-Delivery", "72d3162e-cc78-11e3-81ab-4c9367dc0958")
                        .header("X-Hub-Signature-256", "sha256=abc123")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .hasStatus(202);
        // The bytes as sent, newline included: the signature is computed over exactly these.
        then(webhooks)
                .should()
                .receive(eq("issues"), eq("72d3162e-cc78-11e3-81ab-4c9367dc0958"), eq("sha256=abc123"), aryEq(BODY));
    }

    @ParameterizedTest
    @CsvSource({"QUEUED, 202", "DUPLICATE, 202", "IGNORED, 204", "UNAUTHORIZED, 401", "MALFORMED, 400"})
    void answersEachOutcomeWithItsStatus(WebhookOutcome outcome, int status) {
        given(webhooks.receive(any(), any(), any(), any())).willReturn(outcome);

        assertThat(mvc.post()
                        .uri("/webhooks/github")
                        .header("X-GitHub-Event", "issues")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .hasStatus(status);
    }

    @Test
    void passesMissingHeadersAndAnEmptyBodyOnForTheCheckToRefuse() {
        given(webhooks.receive(any(), any(), any(), any())).willReturn(WebhookOutcome.UNAUTHORIZED);

        assertThat(mvc.post().uri("/webhooks/github")).hasStatus(401);
        then(webhooks).should().receive(eq(null), eq(null), eq(null), aryEq(new byte[0]));
    }
}
