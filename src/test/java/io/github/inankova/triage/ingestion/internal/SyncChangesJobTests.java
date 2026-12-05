package io.github.inankova.triage.ingestion.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;

import io.github.inankova.triage.ingestion.IssueSync;
import io.github.inankova.triage.ingestion.SyncResult;
import io.github.inankova.triage.jobs.Job;
import org.junit.jupiter.api.Test;

/** The SYNC_CHANGES job the scheduled sync queues (ROADMAP P6.6). */
class SyncChangesJobTests {

    private final IssueSync sync = mock(IssueSync.class);

    private final SyncChangesJob job = new SyncChangesJob(sync);

    @Test
    void syncsWhatChangedInTheRepositoryOfThePayload() {
        given(sync.syncChanges("spring-projects/spring-boot")).willReturn(new SyncResult(12, 10));

        // As PostgreSQL's jsonb gives the payload back, with its own spacing.
        job.handle(new Job(1, "SYNC_CHANGES", "{\"repo\": \"spring-projects/spring-boot\"}", 1, 5));

        assertThat(job.type()).isEqualTo("SYNC_CHANGES");
        then(sync).should().syncChanges("spring-projects/spring-boot");
    }
}
