package io.github.inankova.triage;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.List;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * A signed GitHub delivery through the whole app, from the security filters to the job table (ROADMAP P6.4). The
 * workers are off in tests, so the job stays PENDING and GitHub is never called.
 */
@SpringBootTest(properties = "triage.webhook.secret=" + GitHubWebhookIntegrationTests.SECRET)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class GitHubWebhookIntegrationTests {

    static final String SECRET = "test-only-webhook-secret";

    private static final String DELIVERY = "72d3162e-cc78-11e3-81ab-4c9367dc0958";

    // Pretty-printed and with a non-ASCII character, as GitHub sends it: the signature is over these exact UTF-8 bytes.
    private static final byte[] BODY = """
            {
              "action": "edited",
              "issue": {"number": 7, "title": "Démarrage échoue"},
              "repository": {"full_name": "example-user-1/sandbox"}
            }
            """.getBytes(StandardCharsets.UTF_8);

    private final MockMvcTester mvc;

    private final JdbcClient jdbc;

    GitHubWebhookIntegrationTests(@Autowired MockMvcTester mvc, @Autowired JdbcClient jdbc) {
        this.mvc = mvc;
        this.jdbc = jdbc;
    }

    @Test
    void queuesOneSyncPerDeliveryHoweverOftenGitHubSendsIt() throws Exception {
        String signature = "sha256=" + hmacSha256Hex(SECRET, BODY);

        assertThat(deliver(signature)).hasStatus(202);
        assertThat(deliver(signature)).hasStatus(202); // GitHub sends again when it saw no answer in time

        assertThat(jdbc.sql("SELECT type || ' ' || status || ' ' || idempotency_key || ' ' || payload::text FROM job")
                        .query(String.class)
                        .list())
                .isEqualTo(List.of("SYNC_ISSUE PENDING github-delivery:" + DELIVERY
                        + " {\"repo\": \"example-user-1/sandbox\", \"number\": 7}"));
    }

    @Test
    void refusesAForgedDelivery() throws Exception {
        String signedWithAnotherSecret = "sha256=" + hmacSha256Hex("guessed-secret", BODY);

        assertThat(deliver(signedWithAnotherSecret)).hasStatus(401);
    }

    private MvcTestResult deliver(String signature) {
        return mvc.post()
                .uri("/webhooks/github")
                .header("X-GitHub-Event", "issues")
                .header("X-GitHub-Delivery", DELIVERY)
                .header("X-Hub-Signature-256", signature)
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY)
                .exchange();
    }

    /** Computed here on its own, not with the code under test, so a mistake there can't hide in both. */
    private static String hmacSha256Hex(String secret, byte[] body) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(body));
    }
}
