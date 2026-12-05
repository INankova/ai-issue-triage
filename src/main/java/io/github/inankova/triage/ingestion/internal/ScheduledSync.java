package io.github.inankova.triage.ingestion.internal;

import io.github.inankova.triage.issues.IssueRepository;
import io.github.inankova.triage.jobs.JobQueue;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * The scheduled incremental sync (ROADMAP P6.6), a fallback for webhook deliveries that never arrived, for example
 * while the app was down. On each tick of {@code triage.sync.cron} it queues one SYNC_CHANGES job per repository, and
 * the job fetches everything that changed since the newest stored update.
 *
 * <p>It only queues; a worker runs the sync. That brings retries with backoff and the admin page for free, and keeps
 * the scheduler's single thread free for the job dispatcher, which polls every second on the same thread.
 *
 * <p>The job's key holds the minute of the tick, so instances that tick in the same minute queue one job between them.
 */
class ScheduledSync {

    private static final Logger log = LoggerFactory.getLogger(ScheduledSync.class);

    private final JobQueue queue;

    private final IssueRepository issues;

    private final SyncProperties properties;

    private final Clock clock;

    ScheduledSync(JobQueue queue, IssueRepository issues, SyncProperties properties, Clock clock) {
        this.queue = queue;
        this.issues = issues;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(cron = "${triage.sync.cron}")
    void queueSyncs() {
        Instant tick = clock.instant().truncatedTo(ChronoUnit.MINUTES);
        for (String repo : properties.repositories()) {
            if (issues.findNewestUpdatedAt(repo).isEmpty()) {
                log.warn("Skipped the scheduled sync of {}: no issues stored yet, so run the import first", repo);
                continue;
            }
            if (queue.enqueue(SyncChangesJob.TYPE, new SyncChangesPayload(repo).toJson(), key(repo, tick))) {
                log.info("Queued the scheduled sync of {}", repo);
            }
        }
    }

    /** For example {@code sync-changes:spring-projects/spring-boot:2026-12-05T15:00:00Z}. */
    private static String key(String repo, Instant tick) {
        return "sync-changes:" + repo + ":" + tick;
    }
}
