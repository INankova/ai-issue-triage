package io.github.inankova.triage.ingestion.internal;

import io.github.inankova.triage.ingestion.IssueSync;
import io.github.inankova.triage.ingestion.SyncResult;
import io.github.inankova.triage.jobs.Job;
import io.github.inankova.triage.jobs.JobHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Syncs everything that changed in one repository since the newest stored update (ROADMAP P6.6). {@link ScheduledSync}
 * queues it. Each upsert starts the pipeline if the issue's text is new (P6.3). Safe to run again: the upsert is
 * idempotent, and a second run finds little or nothing new.
 */
@Component
class SyncChangesJob implements JobHandler {

    static final String TYPE = "SYNC_CHANGES";

    private static final Logger log = LoggerFactory.getLogger(SyncChangesJob.class);

    private final IssueSync sync;

    SyncChangesJob(IssueSync sync) {
        this.sync = sync;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void handle(Job job) {
        String repo = SyncChangesPayload.fromJson(job.payload()).repo();
        SyncResult result = sync.syncChanges(repo);
        log.info(
                "Synced {}: GitHub listed {} updated entries, {} of them issues, all upserted",
                repo,
                result.seen(),
                result.upserted());
    }
}
