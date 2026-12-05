package io.github.inankova.triage.ingestion.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

import io.github.inankova.triage.issues.IssueRepository;
import io.github.inankova.triage.jobs.JobQueue;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** What one tick of the scheduled sync queues (ROADMAP P6.6). */
class ScheduledSyncTests {

    private static final String SPRING_BOOT = "spring-projects/spring-boot";

    private static final String SANDBOX = "example-user-1/sandbox";

    /** The hourly tick at 15:00, a quarter of a second late, as a scheduler can be. */
    private static final Instant TICK = Instant.parse("2026-12-05T15:00:00.250Z");

    private final JobQueue queue = mock(JobQueue.class);

    private final IssueRepository issues = mock(IssueRepository.class);

    @Test
    void queuesOneSyncPerRepositoryKeyedByTheMinuteOfTheTick() {
        given(issues.findNewestUpdatedAt(anyString())).willReturn(Optional.of(Instant.parse("2026-12-05T14:40:00Z")));

        scheduledSync(SPRING_BOOT, SANDBOX).queueSyncs();

        // Every instance that ticks in this minute builds the same key, so they queue one job between them.
        then(queue)
                .should()
                .enqueue(
                        "SYNC_CHANGES",
                        "{\"repo\":\"spring-projects/spring-boot\"}",
                        "sync-changes:spring-projects/spring-boot:2026-12-05T15:00:00Z");
        then(queue)
                .should()
                .enqueue(
                        "SYNC_CHANGES",
                        "{\"repo\":\"example-user-1/sandbox\"}",
                        "sync-changes:example-user-1/sandbox:2026-12-05T15:00:00Z");
    }

    @Test
    void skipsARepositoryWithNothingStoredYet() {
        // The sync fetches what changed since the newest stored update; without one, the import has to come first.
        given(issues.findNewestUpdatedAt(SANDBOX)).willReturn(Optional.empty());

        scheduledSync(SANDBOX).queueSyncs();

        then(queue).should(never()).enqueue(anyString(), anyString(), anyString());
    }

    @Test
    void acceptsOnlyRepositoriesAsOwnerSlashName() {
        assertThat(new SyncProperties(List.of(SPRING_BOOT, SANDBOX)).repositories())
                .containsExactly(SPRING_BOOT, SANDBOX);
        assertThat(new SyncProperties(null).repositories()).isEmpty();
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new SyncProperties(List.of("spring-boot")))
                .withMessageContaining("triage.sync.repositories");
    }

    private ScheduledSync scheduledSync(String... repositories) {
        return new ScheduledSync(
                queue, issues, new SyncProperties(List.of(repositories)), Clock.fixed(TICK, ZoneOffset.UTC));
    }
}
