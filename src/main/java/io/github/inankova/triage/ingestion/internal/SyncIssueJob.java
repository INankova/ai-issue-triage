package io.github.inankova.triage.ingestion.internal;

import io.github.inankova.triage.ingestion.IssueSync;
import io.github.inankova.triage.jobs.Job;
import io.github.inankova.triage.jobs.JobHandler;
import io.github.inankova.triage.jobs.JobLogContext;
import org.springframework.stereotype.Component;

/**
 * Syncs one issue from GitHub after a webhook delivery (ROADMAP P6.4). The upsert then starts the pipeline if the
 * issue's text is new (P6.3). Safe to run again: the upsert is idempotent.
 */
@Component
class SyncIssueJob implements JobHandler {

    static final String TYPE = "SYNC_ISSUE";

    private final IssueSync sync;

    SyncIssueJob(IssueSync sync) {
        this.sync = sync;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void handle(Job job) {
        SyncIssuePayload payload = SyncIssuePayload.fromJson(job.payload());
        JobLogContext.putIssue(payload.repo(), payload.number());
        sync.syncIssue(payload.repo(), payload.number());
    }
}
