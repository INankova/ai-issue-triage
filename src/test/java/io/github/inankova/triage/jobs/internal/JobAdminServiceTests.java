package io.github.inankova.triage.jobs.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.inankova.triage.TestcontainersConfiguration;
import io.github.inankova.triage.jobs.FailedJob;
import io.github.inankova.triage.jobs.Job;
import io.github.inankova.triage.jobs.JobStatus;
import io.github.inankova.triage.jobs.JobTypeCounts;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/** What the admin page reads from the job table, and running a dead job again (ROADMAP P6.2). */
@DataJpaTest
@Import(TestcontainersConfiguration.class)
class JobAdminServiceTests {

    private static final Instant NOW = Instant.parse("2026-12-04T09:00:00Z");

    private final JdbcClient jdbc;

    private final JobStore store;

    private final JobAdminService admin;

    JobAdminServiceTests(@Autowired JdbcClient jdbc) {
        this.jdbc = jdbc;
        this.store = new JobStore(jdbc);
        this.admin = new JobAdminService(jdbc, store, Clock.fixed(NOW.plus(Duration.ofHours(1)), ZoneOffset.UTC));
    }

    @Test
    void countsTheJobsOfEachTypeByStatus() {
        store.enqueue("EMBED", "{}", "embed:1", NOW.minusSeconds(2));
        store.enqueue("EMBED", "{}", "embed:2", NOW.minusSeconds(1));
        store.enqueue("EMBED", "{}", "embed:3", NOW);
        store.enqueue("CLASSIFY", "{}", "classify:1", NOW);
        store.complete(claimNext("EMBED"), NOW); // embed:1 done
        claimNext("EMBED"); // embed:2 running

        assertThat(admin.counts())
                .containsExactly(new JobTypeCounts("CLASSIFY", 1, 0, 0, 0), new JobTypeCounts("EMBED", 1, 1, 1, 0));
    }

    @Test
    void listsTheDeadJobsAndThoseWaitingForAnotherTryTheMostRecentFailureFirst() {
        store.enqueue("EMBED", "{}", "embed:dead", NOW.minusSeconds(3), 1);
        store.enqueue("EMBED", "{}", "embed:retrying", NOW.minusSeconds(2));
        store.enqueue("EMBED", "{}", "embed:done", NOW.minusSeconds(1));
        store.enqueue("EMBED", "{}", "embed:waiting", NOW.plus(Duration.ofHours(2))); // never tried: not a failure
        store.markDead(claimNext("EMBED"), "IllegalStateException: dead", NOW.plusSeconds(60));
        store.retry(claimNext("EMBED"), "IllegalStateException: try again", NOW.plusSeconds(180), NOW.plusSeconds(120));
        store.complete(claimNext("EMBED"), NOW);

        assertThat(admin.failed(50))
                .extracting(
                        FailedJob::idempotencyKey,
                        FailedJob::status,
                        FailedJob::attempts,
                        FailedJob::maxAttempts,
                        FailedJob::lastError,
                        FailedJob::updatedAt)
                .containsExactly(
                        tuple(
                                "embed:retrying",
                                JobStatus.PENDING,
                                1,
                                JobStore.DEFAULT_MAX_ATTEMPTS,
                                "IllegalStateException: try again",
                                NOW.plusSeconds(120)),
                        tuple("embed:dead", JobStatus.DEAD, 1, 1, "IllegalStateException: dead", NOW.plusSeconds(60)));
        assertThat(admin.failed(50).getFirst().runAfter()).isEqualTo(NOW.plusSeconds(180)); // its next try
        assertThat(admin.failed(1)).hasSize(1);
    }

    @Test
    void runsADeadJobAgainAndNothingElse() {
        long id = store.enqueue("EMBED", "{}", "embed:1", NOW, 1).orElseThrow();
        store.markDead(claimNext("EMBED"), "IllegalStateException: dead", NOW);

        assertThat(admin.runAgain(id)).isTrue();

        assertThat(jdbc.sql("SELECT status FROM job").query(String.class).single())
                .isEqualTo("PENDING");
        assertThat(admin.failed(50)).isEmpty();
        assertThat(admin.runAgain(id)).isFalse(); // waiting now, not dead
        assertThat(admin.runAgain(-1)).isFalse(); // no such job
    }

    /** Claims the due EMBED job that has waited longest. */
    private Job claimNext(String type) {
        return store.claim(type, 1, "worker-1", NOW).getFirst();
    }
}
