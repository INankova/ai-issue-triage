package io.github.inankova.triage.ingestion.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** The check of GitHub's {@code X-Hub-Signature-256} header (ROADMAP P6.4, DESIGN §12). */
class WebhookSignatureTests {

    // The example in GitHub's guide "Validating webhook deliveries": this secret and body give this signature.
    private static final String SECRET = "It's a Secret to Everybody";

    private static final byte[] BODY = "Hello, World!".getBytes(StandardCharsets.UTF_8);

    private static final String SIGNATURE = "sha256=757107ea0eb2509fc211221cce984b8a37570b6d7586c22c46f4379c8b043e17";

    @Test
    void acceptsTheSignatureFromGitHubsGuide() {
        assertThat(WebhookSignature.isValid(SECRET, BODY, SIGNATURE)).isTrue();
    }

    @Test
    void rejectsAnInvalidSignature() {
        String lastDigitChanged = SIGNATURE.substring(0, SIGNATURE.length() - 1) + "8";

        assertThat(WebhookSignature.isValid(SECRET, BODY, lastDigitChanged)).isFalse();
        assertThat(WebhookSignature.isValid("another secret", BODY, SIGNATURE)).isFalse();
        // The signature covers the exact bytes: one more space is another body.
        assertThat(WebhookSignature.isValid(SECRET, "Hello,  World!".getBytes(StandardCharsets.UTF_8), SIGNATURE))
                .isFalse();
    }

    @Test
    void rejectsAMissingSignature() {
        assertThat(WebhookSignature.isValid(SECRET, BODY, null)).isFalse();
        assertThat(WebhookSignature.isValid(SECRET, BODY, "")).isFalse();
        // The right digest without its prefix, or the old SHA-1 header's prefix, isn't the header we check.
        assertThat(WebhookSignature.isValid(SECRET, BODY, SIGNATURE.substring("sha256=".length())))
                .isFalse();
        assertThat(WebhookSignature.isValid(SECRET, BODY, SIGNATURE.replace("sha256=", "sha1=")))
                .isFalse();
    }

    @Test
    void rejectsEverythingWithoutASecret() {
        // An unset TRIAGE_WEBHOOK_SECRET gives a blank secret. It lets nothing through, so a forgotten setting can't
        // leave the endpoint open.
        assertThat(WebhookSignature.isValid("", BODY, SIGNATURE)).isFalse();
        assertThat(WebhookSignature.isValid(" ", BODY, SIGNATURE)).isFalse();
        assertThat(WebhookSignature.isValid(null, BODY, SIGNATURE)).isFalse();
    }
}
