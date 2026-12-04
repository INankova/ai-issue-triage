package io.github.inankova.triage.similarity.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings of the duplicate judge, from {@code triage.duplicates.*} (ROADMAP P5.5).
 *
 * @param promptVersion the prompt in {@code prompts/duplicate/}, such as {@code v2}; released versions are never edited
 */
@ConfigurationProperties("triage.duplicates")
public record DuplicateProperties(String promptVersion) {

    public DuplicateProperties {
        promptVersion = promptVersion == null ? "v1" : promptVersion;
    }
}
