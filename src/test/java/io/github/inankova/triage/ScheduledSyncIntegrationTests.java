package io.github.inankova.triage;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.inankova.triage.issues.IssueSnapshot;
import io.github.inankova.triage.issues.IssueState;
import io.github.inankova.triage.issues.IssueWriter;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;

/**
 * The scheduled sync through the whole app (ROADMAP P6.6): Spring's scheduler really fires it, here every second, and
 * it queues a SYNC_CHANGES job. The workers are off in tests, so the job stays PENDING and GitHub is never called.
 *
 * <p>{@code @DirtiesContext} closes the app after this class; otherwise the cached context would go on ticking every
 * second while the other test classes run.
 */
@SpringBootTest(
        properties = {
            "triage.sync.enabled=true",
            "triage.sync.cron=* * * * * *",
            "triage.sync.repositories=" + ScheduledSyncIntegrationTests.REPO
        })
@Import(TestcontainersConfiguration.class)
@DirtiesContext
class ScheduledSyncIntegrationTests {

    static final String REPO = "example-user-1/sandbox";

    private static final Instant CREATED = Instant.parse("2026-12-05T10:00:00Z");

    private final IssueWriter issueWriter;

    private final JdbcClient jdbc;

    ScheduledSyncIntegrationTests(@Autowired IssueWriter issueWriter, @Autowired JdbcClient jdbc) {
        this.issueWriter = issueWriter;
        this.jdbc = jdbc;
    }

    @Test
    void theScheduleQueuesASyncOfTheRepository() throws InterruptedException {
        // Ticks before this find nothing stored and skip the repository; the next one queues its sync.
        issueWriter.upsert(new IssueSnapshot(
                8_000_001L,
                REPO,
                1,
                "Startup fails",
                "Body of #1",
                IssueState.OPEN,
                null,
                List.of(),
                "example-user-1",
                false,
                "https://github.com/" + REPO + "/issues/1",
                0,
                CREATED,
                CREATED,
                null));

        List<String> keys = syncJobKeys(Duration.ofSeconds(10));

        assertThat(keys).isNotEmpty().allSatisfy(key -> assertThat(key).startsWith("sync-changes:" + REPO + ":"));
    }

    /** The keys of the queued SYNC_CHANGES jobs, as soon as there is one, or none after {@code timeout}. */
    private List<String> syncJobKeys(Duration timeout) throws InterruptedException {
        Instant deadline = Instant.now().plus(timeout);
        while (true) {
            List<String> keys = jdbc.sql("SELECT idempotency_key FROM job WHERE type = 'SYNC_CHANGES'")
                    .query(String.class)
                    .list();
            if (!keys.isEmpty() || Instant.now().isAfter(deadline)) {
                return keys;
            }
            Thread.sleep(100);
        }
    }
}
