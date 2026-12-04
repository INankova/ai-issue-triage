package io.github.inankova.triage.jobs.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.inankova.triage.TestcontainersConfiguration;
import io.github.inankova.triage.jobs.Job;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/** The job table and its claims (migration V11, ROADMAP P6.1 and P6.2), one worker at a time. */
@DataJpaTest
@Import(TestcontainersConfiguration.class)
class JobStoreTests {

    private static final Instant NOW = Instant.parse("2026-12-04T09:00:00Z");

    private final JdbcClient jdbc;

    private final JobStore store;

    JobStoreTests(@Autowired JdbcClient jdbc) {
        this.jdbc = jdbc;
        this.store = new JobStore(jdbc);
    }

    @Test
    void enqueuesAJobOncePerIdempotencyKey() {
        // A handler may be asked to enqueue the same work twice, for example when an issue is synced again.
        assertThat(store.enqueue("EMBED", "{\"issueId\": 1}", "embed:1:hash-a", NOW))
                .isPresent();
        assertThat(store.enqueue("EMBED", "{\"issueId\": 1}", "embed:1:hash-a", NOW))
                .isEmpty();

        assertThat(statuses()).containsExactly(Map.entry("embed:1:hash-a", "PENDING"));
    }

    @Test
    void claimsDuePendingJobsOfOneTypeAndCountsTheAttempt() {
        store.enqueue("EMBED", "{\"issueId\": 1}", "embed:1", NOW);
        store.enqueue("CLASSIFY", "{\"issueId\": 1}", "classify:1", NOW); // another type
        store.enqueue("EMBED", "{\"issueId\": 2}", "embed:2", NOW);
        store.enqueue("EMBED", "{\"issueId\": 3}", "embed:3", NOW.plusSeconds(60)); // not due yet

        List<Job> claimed = store.claim("EMBED", 10, "worker-1", NOW);

        assertThat(claimed).extracting(Job::payload).containsExactlyInAnyOrder("{\"issueId\": 1}", "{\"issueId\": 2}");
        assertThat(claimed).extracting(Job::attempts).containsOnly(1);
        assertThat(store.claim("EMBED", 10, "worker-2", NOW)).isEmpty(); // RUNNING now, so nobody else gets them
        assertThat(statuses())
                .containsEntry("embed:1", "RUNNING")
                .containsEntry("embed:3", "PENDING")
                .containsEntry("classify:1", "PENDING");
    }

    @Test
    void claimsNoMoreThanTheLimitAndTheLongestDueFirst() {
        for (int i = 1; i <= 5; i++) {
            store.enqueue("EMBED", "{\"n\": " + i + "}", "embed:" + i, NOW.minusSeconds(i)); // embed:5 is due longest
        }

        assertThat(store.claim("EMBED", 2, "worker-1", NOW))
                .extracting(Job::payload)
                .containsExactlyInAnyOrder("{\"n\": 5}", "{\"n\": 4}");
    }

    @Test
    void marksADoneJobDone() {
        store.enqueue("EMBED", "{}", "embed:1", NOW);
        Job job = store.claim("EMBED", 1, "worker-1", NOW).getFirst();

        assertThat(store.complete(job, NOW.plusSeconds(1))).isTrue();

        assertThat(statuses()).containsExactly(Map.entry("embed:1", "DONE"));
    }

    @Test
    void putsAFailedJobBackUntilItsNextTry() {
        store.enqueue("EMBED", "{}", "embed:1", NOW);
        Job first = store.claim("EMBED", 1, "worker-1", NOW).getFirst();

        assertThat(store.retry(first, "IllegalStateException: Ollama is down", NOW.plusSeconds(30), NOW))
                .isTrue();

        assertThat(statuses()).containsExactly(Map.entry("embed:1", "PENDING"));
        assertThat(lastError()).isEqualTo("IllegalStateException: Ollama is down");
        assertThat(store.claim("EMBED", 1, "worker-1", NOW.plusSeconds(29))).isEmpty(); // it waits for its next try
        assertThat(store.claim("EMBED", 1, "worker-1", NOW.plusSeconds(30)))
                .extracting(Job::attempts)
                .containsExactly(2);
    }

    @Test
    void marksAJobDeadSoThatNobodyRunsItAgain() {
        store.enqueue("EMBED", "{}", "embed:1", NOW);
        Job job = store.claim("EMBED", 1, "worker-1", NOW).getFirst();

        assertThat(store.markDead(job, "IllegalStateException: still down", NOW))
                .isTrue();

        assertThat(statuses()).containsExactly(Map.entry("embed:1", "DEAD"));
        assertThat(lastError()).isEqualTo("IllegalStateException: still down");
        assertThat(store.claim("EMBED", 1, "worker-1", NOW.plus(Duration.ofDays(1))))
                .isEmpty();
    }

    @Test
    void takesBackTheJobsClaimedBeforeTheCutoff() {
        store.enqueue("EMBED", "{}", "embed:tries-left", NOW.minusSeconds(2));
        store.enqueue("EMBED", "{}", "embed:last-try", NOW.minusSeconds(1), 1);
        store.claim("EMBED", 2, "a-worker-that-stopped", NOW);
        store.enqueue("EMBED", "{}", "embed:recent", NOW);
        store.claim("EMBED", 1, "worker-2", NOW.plus(Duration.ofMinutes(9)));

        int released = store.releaseStale(NOW.plus(Duration.ofMinutes(5)), NOW.plus(Duration.ofMinutes(10)));

        assertThat(released).isEqualTo(2);
        assertThat(statuses())
                .containsEntry("embed:tries-left", "PENDING") // due again at once
                .containsEntry("embed:last-try", "DEAD") // its one try was used up
                .containsEntry("embed:recent", "RUNNING"); // claimed after the cutoff: probably still working
        assertThat(jdbc.sql("SELECT last_error FROM job WHERE idempotency_key = 'embed:tries-left'")
                        .query(String.class)
                        .single())
                .contains("a-worker-that-stopped");
    }

    @Test
    void ignoresALateWorkerWhoseJobWasTakenBackAndClaimedAgain() {
        // The try number is the claim's token: a worker that answers after its claim was taken back changes nothing.
        store.enqueue("EMBED", "{}", "embed:1", NOW);
        Job first = store.claim("EMBED", 1, "slow-worker", NOW).getFirst();
        store.releaseStale(NOW.plusSeconds(1), NOW.plus(Duration.ofMinutes(11)));
        Job second = store.claim("EMBED", 1, "worker-2", NOW.plus(Duration.ofMinutes(11)))
                .getFirst();

        assertThat(store.complete(first, NOW.plus(Duration.ofMinutes(12)))).isFalse();
        assertThat(store.retry(first, "late", NOW, NOW)).isFalse();
        assertThat(store.markDead(first, "late", NOW)).isFalse();

        assertThat(jdbc.sql("SELECT status || ' ' || locked_by FROM job")
                        .query(String.class)
                        .single())
                .isEqualTo("RUNNING worker-2");
        assertThat(store.complete(second, NOW.plus(Duration.ofMinutes(12)))).isTrue();
    }

    @Test
    void requeuesADeadJobWithFreshTries() {
        long id = store.enqueue("EMBED", "{}", "embed:1", NOW, 1).orElseThrow();
        store.markDead(store.claim("EMBED", 1, "worker-1", NOW).getFirst(), "IllegalStateException: down", NOW);
        Instant later = NOW.plus(Duration.ofHours(1));

        assertThat(store.requeueDead(id, later)).isTrue();

        assertThat(statuses()).containsExactly(Map.entry("embed:1", "PENDING"));
        assertThat(jdbc.sql("SELECT last_error IS NULL FROM job")
                        .query(Boolean.class)
                        .single())
                .isTrue(); // it leaves the list of failed jobs
        // The try count goes on rather than starting at 0 again, so it stays a token no earlier claim can match.
        assertThat(store.claim("EMBED", 1, "worker-1", later))
                .extracting(Job::attempts, Job::maxAttempts)
                .containsExactly(tuple(2, 1 + JobStore.DEFAULT_MAX_ATTEMPTS));
        assertThat(store.requeueDead(id, later)).isFalse(); // RUNNING now, not dead
    }

    private Map<String, String> statuses() {
        return jdbc
                .sql("SELECT idempotency_key, status FROM job")
                .query((rs, row) -> Map.entry(rs.getString(1), rs.getString(2)))
                .list()
                .stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    private String lastError() {
        return jdbc.sql("SELECT last_error FROM job").query(String.class).single();
    }
}
