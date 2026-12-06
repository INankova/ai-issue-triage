package io.github.inankova.triage;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import com.github.tomakehurst.wiremock.WireMockServer;
import io.github.inankova.triage.ingestion.internal.GitHubApiException;
import io.github.inankova.triage.ingestion.internal.GitHubClient;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Secrets never reach the log (DESIGN §13, ROADMAP P8.2). The app starts with a made-up value for every secret it reads
 * from the environment and logs at DEBUG, its own classes and Spring's web and security classes alike. Then it goes
 * through each path that uses a secret: a signed and a forged webhook delivery, a sign-in with the right and with a
 * wrong password, and a GitHub request with the token that GitHub answers, and one it refuses. None of the values may
 * appear in what was printed, from the start of the app to the end of the test.
 */
@SpringBootTest(
        properties = {
            "triage.github.token=" + SecretsNotLoggedTests.GITHUB_TOKEN,
            "triage.webhook.secret=" + SecretsNotLoggedTests.WEBHOOK_SECRET,
            "triage.security.reviewer.username=alice",
            "triage.security.reviewer.password=" + SecretsNotLoggedTests.REVIEWER_PASSWORD,
            // Only the cloud profile uses the key, but a printout of the configuration would show it on any profile.
            "spring.ai.anthropic.api-key=" + SecretsNotLoggedTests.ANTHROPIC_API_KEY,
            "logging.level.io.github.inankova.triage=DEBUG",
            "logging.level.org.springframework.web=DEBUG",
            "logging.level.org.springframework.security=DEBUG"
        })
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class SecretsNotLoggedTests {

    // Made up, and long enough that no other line can contain one by chance.
    static final String GITHUB_TOKEN = "github_pat_test0only0token0for0P82";

    static final String WEBHOOK_SECRET = "test-only-webhook-secret-for-p82";

    static final String REVIEWER_PASSWORD = "test-only-reviewer-password-for-p82";

    static final String ANTHROPIC_API_KEY = "sk-ant-api03-test-only-key-for-p82";

    private static final String REPO = "example-user-1/sandbox";

    private static final byte[] DELIVERY = """
            {"action": "edited", "issue": {"number": 7}, "repository": {"full_name": "example-user-1/sandbox"}}
            """.getBytes(StandardCharsets.UTF_8);

    private static final WireMockServer github =
            new WireMockServer(wireMockConfig().dynamicPort());

    static {
        github.start(); // before the Spring context reads its URL below
    }

    @DynamicPropertySource
    static void pointTheGitHubClientAtWireMock(DynamicPropertyRegistry registry) {
        registry.add("triage.github.base-url", github::baseUrl);
    }

    @AfterAll
    static void stopWireMock() {
        github.stop();
    }

    private final MockMvcTester mvc;

    private final GitHubClient gitHub;

    SecretsNotLoggedTests(@Autowired MockMvcTester mvc, @Autowired GitHubClient gitHub) {
        this.mvc = mvc;
        this.gitHub = gitHub;
    }

    @Test
    void noSecretReachesTheLog(CapturedOutput output) throws IOException {
        // The webhook secret: a delivery signed with it, and one signed with a guess.
        assertThat(deliver("sha256=" + hmacSha256Hex(WEBHOOK_SECRET, DELIVERY))).hasStatus(202);
        assertThat(deliver("sha256=" + hmacSha256Hex("guessed-secret", DELIVERY)))
                .hasStatus(401);

        // The reviewer's password: the right one, then a wrong one that differs only at the end.
        assertThat(signIn(REVIEWER_PASSWORD)).hasRedirectedUrl("/queue");
        assertThat(signIn(REVIEWER_PASSWORD + "x")).hasRedirectedUrl("/login?error");

        // The GitHub token: sent with a request GitHub answers, and with one it refuses as if the token were wrong.
        github.stubFor(get(urlPathEqualTo("/repos/" + REPO + "/issues/7"))
                .willReturn(aResponse()
                        .withHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                        .withBody(new ClassPathResource("fixtures/github/issue-52951.json").getContentAsByteArray())));
        github.stubFor(get(urlPathEqualTo("/repos/" + REPO + "/issues/8"))
                .willReturn(aResponse()
                        .withStatus(401)
                        .withHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                        .withBody("{\"message\": \"Bad credentials\"}")));
        assertThat(gitHub.fetchIssue(REPO, 7)).isNotNull();
        assertThatThrownBy(() -> gitHub.fetchIssue(REPO, 8)).isInstanceOf(GitHubApiException.class);
        github.verify(
                2,
                getRequestedFor(urlPathMatching("/repos/" + REPO + "/issues/[78]"))
                        .withHeader(
                                "Authorization", equalTo("Bearer " + GITHUB_TOKEN))); // so the token was really used

        // The output holds the start of the app too, which prints the most about its configuration.
        assertThat(output.getAll()).contains("Started SecretsNotLoggedTests");
        assertThat(output.getAll())
                .doesNotContain(GITHUB_TOKEN)
                .doesNotContain(WEBHOOK_SECRET)
                .doesNotContain(REVIEWER_PASSWORD)
                .doesNotContain(ANTHROPIC_API_KEY);
    }

    private MvcTestResult deliver(String signature) {
        return mvc.post()
                .uri("/webhooks/github")
                .header("X-GitHub-Event", "issues")
                .header("X-GitHub-Delivery", "72d3162e-cc78-11e3-81ab-4c9367dc0958")
                .header("X-Hub-Signature-256", signature)
                .contentType(MediaType.APPLICATION_JSON)
                .content(DELIVERY)
                .exchange();
    }

    private MvcTestResult signIn(String password) {
        return mvc.post()
                .uri("/login")
                .with(csrf())
                .param("username", "alice")
                .param("password", password)
                .exchange();
    }

    private static String hmacSha256Hex(String secret, byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(body));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
