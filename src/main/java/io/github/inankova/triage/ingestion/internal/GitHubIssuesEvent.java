package io.github.inankova.triage.ingestion.internal;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

/**
 * The body of an {@code issues} webhook delivery, with only the fields we read (P6.4). The issue itself is in there
 * too, but {@link SyncIssueJob} reads it from GitHub again, so a late delivery can't store old text.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
record GitHubIssuesEvent(String action, IssueRef issue, RepositoryRef repository) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    record IssueRef(int number) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record RepositoryRef(String fullName) {}
}
