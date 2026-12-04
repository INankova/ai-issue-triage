package io.github.inankova.triage.jobs.internal;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.inankova.triage.TestcontainersConfiguration;
import io.github.inankova.triage.jobs.Job;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/** The job table and its claims (migration V11, ROADMAP P6.1), one worker at a time. */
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
    void claimsDuePendingJobsOfOneTypeOldestFirstAndCountsTheAttempt() {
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

        store.complete(job.id(), NOW.plusSeconds(1));

        assertThat(statuses()).containsExactly(Map.entry("embed:1", "DONE"));
    }

    @Test
    void putsAFailedJobBackWithTheErrorUntilItRunsOutOfAttempts() {
        store.enqueue("EMBED", "{}", "embed:1", NOW, 2); // at most 2 attempts

        Job first = store.claim("EMBED", 1, "worker-1", NOW).getFirst();
        store.fail(first, "IllegalStateException: Ollama is down", NOW);
        assertThat(statuses()).containsExactly(Map.entry("embed:1", "PENDING"));
        assertThat(lastError()).isEqualTo("IllegalStateException: Ollama is down");

        Job second = store.claim("EMBED", 1, "worker-1", NOW).getFirst();
        assertThat(second.attempts()).isEqualTo(2);
        store.fail(second, "IllegalStateException: still down", NOW);
        assertThat(statuses()).containsExactly(Map.entry("embed:1", "DEAD")); // no third try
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
