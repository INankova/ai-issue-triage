package io.github.inankova.triage.ingestion.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * Settings of the GitHub webhook, from {@code triage.webhook.*} (ROADMAP P6.4).
 *
 * @param secret the secret set on the webhook in GitHub, from {@code TRIAGE_WEBHOOK_SECRET}. Blank means every
 *     delivery is refused: there is no default secret
 */
@ConfigurationProperties("triage.webhook")
public record WebhookProperties(String secret) {

    public boolean hasSecret() {
        return StringUtils.hasText(secret);
    }

    /** Never prints the secret, so logging these properties can't leak it. */
    @Override
    public String toString() {
        return "WebhookProperties[secret=" + (hasSecret() ? "****" : "none") + "]";
    }
}
