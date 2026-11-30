package io.github.inankova.triage.triage.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Classification settings from {@code triage.classification.*}.
 *
 * @param promptVersion which {@code prompts/triage/<version>.st} to use, such as {@code v1}; an eval run can pick
 *     another one (P3.6)
 * @param autoAcceptThreshold the confidence from which a valid result is used without a human look (DESIGN §8.5).
 *     {@code null}, the default, auto-accepts nothing: a model's confidence means little until the dev split shows
 *     which threshold keeps 95% precision (P3.6)
 */
@ConfigurationProperties("triage.classification")
public record TriageProperties(String promptVersion, Double autoAcceptThreshold) {

    public TriageProperties {
        promptVersion = promptVersion == null ? "v1" : promptVersion;
        if (autoAcceptThreshold != null && !(autoAcceptThreshold >= 0 && autoAcceptThreshold <= 1)) {
            throw new IllegalArgumentException(
                    "triage.classification.auto-accept-threshold must be between 0 and 1, was " + autoAcceptThreshold);
        }
    }
}
