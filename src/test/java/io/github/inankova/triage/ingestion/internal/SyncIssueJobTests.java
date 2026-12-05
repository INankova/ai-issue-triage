package io.github.inankova.triage.ingestion.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;

import io.github.inankova.triage.ingestion.IssueSync;
import io.github.inankova.triage.jobs.Job;
import org.junit.jupiter.api.Test;

/** The SYNC_ISSUE job a webhook delivery queues (ROADMAP P6.4). */
class SyncIssueJobTests {

    private final IssueSync sync = mock(IssueSync.class);

    private final SyncIssueJob job = new SyncIssueJob(sync);

    @Test
    void syncsTheIssueOfThePayloadFromGitHub() {
        // As PostgreSQL's jsonb gives the payload back, with its own spacing.
        job.handle(new Job(1, "SYNC_ISSUE", "{\"repo\": \"example-user-1/sandbox\", \"number\": 101}", 1, 5));

        assertThat(job.type()).isEqualTo("SYNC_ISSUE");
        then(sync).should().syncIssue("example-user-1/sandbox", 101);
    }
}
