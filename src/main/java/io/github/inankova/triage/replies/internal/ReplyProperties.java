package io.github.inankova.triage.replies.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings of the reply drafting, from {@code triage.replies.*} (ROADMAP P7.2).
 *
 * @param promptVersion the prompt in {@code prompts/reply/}, such as {@code v1}; released versions are never edited
 */
@ConfigurationProperties("triage.replies")
public record ReplyProperties(String promptVersion) {

    public ReplyProperties {
        promptVersion = promptVersion == null ? "v1" : promptVersion;
    }
}
