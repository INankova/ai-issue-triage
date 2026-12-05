package io.github.inankova.triage.ingestion.internal;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Checks GitHub's {@code X-Hub-Signature-256} header (DESIGN §12, ROADMAP P6.4): {@code sha256=} followed by the hex
 * HMAC-SHA256 of the request body, keyed with the webhook's secret. Only GitHub and we know the secret, so only they
 * can sign a body.
 */
final class WebhookSignature {

    private static final String PREFIX = "sha256=";

    private WebhookSignature() {}

    /**
     * Whether the header is the signature of this body under this secret. A blank secret lets nothing through.
     *
     * <p>{@link MessageDigest#isEqual} compares in constant time: it doesn't stop at the first different byte, as
     * {@code String.equals} does. Otherwise an attacker could time the answers and find the signature byte by byte.
     */
    static boolean isValid(String secret, byte[] body, String signatureHeader) {
        if (secret == null || secret.isBlank() || signatureHeader == null) {
            return false;
        }
        byte[] expected = (PREFIX + hmacSha256Hex(secret, body)).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, signatureHeader.getBytes(StandardCharsets.UTF_8));
    }

    /** The HMAC-SHA256 of the body, keyed with the secret's UTF-8 bytes, as lowercase hex like GitHub sends it. */
    static String hmacSha256Hex(String secret, byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(body));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("This JVM can't compute HmacSHA256", e); // every JVM must support it
        }
    }
}
