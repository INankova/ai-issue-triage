package io.github.inankova.triage.triage.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Classification settings from {@code triage.classification.*}.
 *
 * @param promptVersion which {@code prompts/triage/<version>.st} to use, such as {@code v1}; an eval run can pick
 *     another one (P3.6)
 */
@ConfigurationProperties("triage.classification")
public record TriageProperties(String promptVersion) {

    public TriageProperties {
        promptVersion = promptVersion == null ? "v1" : promptVersion;
    }
}
