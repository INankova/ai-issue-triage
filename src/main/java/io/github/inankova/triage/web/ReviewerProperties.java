package io.github.inankova.triage.web;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * The reviewer account, bound from {@code triage.security.reviewer.*} (ROADMAP P4.5). {@code application.yml} fills
 * it from the {@code TRIAGE_REVIEWER_USERNAME} and {@code TRIAGE_REVIEWER_PASSWORD} environment variables.
 *
 * @param password blank means there is no reviewer account, and the app stays read-only
 */
@ConfigurationProperties("triage.security.reviewer")
public record ReviewerProperties(String username, String password) {

    public boolean hasPassword() {
        return StringUtils.hasText(password);
    }

    /** Never prints the password, so logging these properties can't leak it. */
    @Override
    public String toString() {
        return "ReviewerProperties[username=" + username + ", password=" + (hasPassword() ? "****" : "none") + "]";
    }
}
