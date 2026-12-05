package io.github.inankova.triage.ingestion.internal;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Which repositories the scheduled sync covers, from {@code triage.sync.repositories} (ROADMAP P6.6). Whether it runs
 * ({@code triage.sync.enabled}) and when ({@code triage.sync.cron}) are read where they're used: by the condition on
 * {@link ScheduledSyncConfiguration} and by {@code @Scheduled} on {@link ScheduledSync}.
 *
 * @param repositories as {@code owner/name}; each must have been imported first. Missing means none
 */
@ConfigurationProperties("triage.sync")
public record SyncProperties(List<String> repositories) {

    public SyncProperties {
        repositories = repositories == null ? List.of() : List.copyOf(repositories);
        for (String repo : repositories) {
            if (!GitHubClient.isRepository(repo)) {
                throw new IllegalArgumentException(
                        "triage.sync.repositories must name repositories as owner/name, got: " + repo);
            }
        }
    }
}
