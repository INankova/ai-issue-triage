package io.github.inankova.triage.jobs.internal;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.inankova.triage.TestcontainersConfiguration;
import io.github.inankova.triage.jobs.Job;
import io.github.inankova.triage.jobs.JobHandler;
import io.github.inankova.triage.jobs.JobLogContext;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Workers running jobs on virtual threads against the real database (ROADMAP P6.1 and P6.2). No test transaction: the
 * workers' threads must see the enqueued jobs, so every statement commits, and the table is emptied after each test.
 */
@DataJpaTest
@Import(TestcontainersConfiguration.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JobDispatcherTests {

    private static final Instant T0 = Instant.parse("2026-12-04T09:00:00Z");

    /** Jitter at its lowest: half of each wait, so 15 s after the first failed try and 30 s after the second. */
    private static final Backoff BACKOFF = new Backoff(() -> 0.0);

    private final JdbcClient jdbc;

    private final JobStore store;

    /** Keeps the metrics in memory, so a test can read them. */
    private final MeterRegistry meters = new SimpleMeterRegistry();

    JobDispatcherTests(@Autowired JdbcClient jdbc) {
        this.jdbc = jdbc;
        this.store = new JobStore(jdbc);
    }

    @AfterEach
    void emptyTheQueue() {
        jdbc.sql("DELETE FROM job").update();
    }

    @Test
    void manyWorkersProcessEveryJobExactlyOnce() throws Exception {
        // 4 dispatchers stand for 4 instances of the app, all claiming from the same table at the same time.
        int jobs = 200;
        for (int i = 1; i <= jobs; i++) {
            store.enqueue("EMBED", "{\"n\": " + i + "}", "embed:" + i, Instant.now());
        }
        Map<Long, AtomicInteger> runs = new ConcurrentHashMap<>();
        CountingHandler handler = new CountingHandler("EMBED", 3, runs, Duration.ofMillis(5));
        List<JobDispatcher> workers = new ArrayList<>();
        for (int w = 1; w <= 4; w++) {
            workers.add(new JobDispatcher(store, List.of(handler), BACKOFF, Clock.systemUTC(), "worker-" + w, meters));
        }

        try (ExecutorService pollers = Executors.newFixedThreadPool(workers.size())) {
            List<Future<?>> polling = new ArrayList<>();
            for (JobDispatcher worker : workers) {
                polling.add(pollers.submit(() -> {
                    pollUntil(worker, () -> doneJobs() == jobs);
                    return null; // a Callable, so pollUntil may throw
                }));
            }
            for (Future<?> poll : polling) {
                poll.get();
            }
        }
        workers.forEach(JobDispatcher::close);

        assertThat(runs).hasSize(jobs);
        assertThat(runs.values()).allMatch(count -> count.get() == 1, "each job ran exactly once");
        assertThat(doneJobs()).isEqualTo(jobs);
        assertThat(lockedBy()).hasSizeGreaterThan(1); // the work really was shared
    }

    @Test
    void runsAtMostTheHandlersConcurrencyAtOnce() throws Exception {
        for (int i = 1; i <= 30; i++) {
            store.enqueue("CLASSIFY", "{}", "classify:" + i, Instant.now());
        }
        Map<Long, AtomicInteger> runs = new ConcurrentHashMap<>();
        CountingHandler handler = new CountingHandler("CLASSIFY", 3, runs, Duration.ofMillis(30));
        JobDispatcher worker =
                new JobDispatcher(store, List.of(handler), BACKOFF, Clock.systemUTC(), "worker-1", meters);

        pollUntil(worker, () -> doneJobs() == 30);
        worker.close();

        assertThat(handler.mostAtOnce.get()).isEqualTo(3); // in parallel, but never more than 3
        assertThat(runs).hasSize(30);
    }

    @Test
    void triesAFailedJobAgainAfterItsBackoffUntilItWorks() {
        TestClock clock = new TestClock(T0);
        store.enqueue("EMBED", "{}", "embed:1", T0);
        FlakyHandler handler = new FlakyHandler(2); // fails twice, then works

        runDueJobs(handler, clock); // try 1 fails
        assertThat(row()).isEqualTo(new Row("PENDING", 1, T0.plusSeconds(15), "IllegalStateException: Ollama is down"));

        runDueJobs(handler, clock); // too early: it waits for its next try
        assertThat(handler.calls).hasValue(1);

        clock.advance(Duration.ofSeconds(15));
        runDueJobs(handler, clock); // try 2 fails, and the wait doubles
        assertThat(row().runAfter()).isEqualTo(T0.plusSeconds(15 + 30));

        clock.advance(Duration.ofSeconds(30));
        runDueJobs(handler, clock); // try 3 works

        assertThat(row().status()).isEqualTo("DONE");
        assertThat(row().attempts()).isEqualTo(3);
    }

    @Test
    void marksAJobDeadWhenItsLastTryFails() {
        TestClock clock = new TestClock(T0);
        store.enqueue("EMBED", "{}", "embed:1", T0, 2);
        FlakyHandler handler = new FlakyHandler(Integer.MAX_VALUE); // never works

        runDueJobs(handler, clock);
        clock.advance(Duration.ofHours(1));
        runDueJobs(handler, clock); // the second and last try
        assertThat(row().status()).isEqualTo("DEAD");
        assertThat(row().lastError()).isEqualTo("IllegalStateException: Ollama is down");

        clock.advance(Duration.ofDays(1));
        runDueJobs(handler, clock);

        assertThat(handler.calls).hasValue(2); // nobody ran it again
    }

    @Test
    void countsEachFailedTryByTypeAndWhetherItWillBeTriedAgain() {
        TestClock clock = new TestClock(T0);
        store.enqueue("EMBED", "{}", "embed:1", T0, 2);
        FlakyHandler handler = new FlakyHandler(Integer.MAX_VALUE); // never works

        runDueJobs(handler, clock); // try 1 of 2 fails: tried again later
        clock.advance(Duration.ofHours(1));
        runDueJobs(handler, clock); // try 2 of 2 fails: dead

        assertThat(failedTries("retry")).isEqualTo(1);
        assertThat(failedTries("dead")).isEqualTo(1);
    }

    @Test
    void putsTheJobIdIntoTheLoggingContextWhileTheJobRuns() {
        long id = store.enqueue("EMBED", "{}", "embed:1", T0).orElseThrow();
        AtomicReference<String> seen = new AtomicReference<>();
        JobHandler handler = new JobHandler() {
            @Override
            public String type() {
                return "EMBED";
            }

            @Override
            public void handle(Job job) {
                seen.set(MDC.get(JobLogContext.JOB_ID)); // what each log line of the job carries
            }
        };

        runDueJobs(handler, new TestClock(T0));

        assertThat(seen).hasValue(String.valueOf(id));
    }

    @Test
    void takesBackAJobWhoseWorkerStoppedAnswering() {
        store.enqueue("EMBED", "{}", "embed:1", T0);
        store.claim("EMBED", 1, "a-worker-that-stopped", T0);
        TestClock clock = new TestClock(T0.plus(Duration.ofMinutes(9)));
        JobDispatcher worker = new JobDispatcher(store, List.of(), BACKOFF, clock, "worker-1", meters);

        worker.recoverStale();
        assertThat(row().status()).isEqualTo("RUNNING"); // 9 minutes: maybe still working

        clock.advance(Duration.ofMinutes(2));
        worker.recoverStale();
        worker.close();

        assertThat(row().status()).isEqualTo("PENDING"); // 11 minutes: taken back, and due again at once
    }

    /** One poll, as the scheduler would make it, and then a wait until the jobs it started have finished. */
    private void runDueJobs(JobHandler handler, Clock clock) {
        try (JobDispatcher worker = new JobDispatcher(store, List.of(handler), BACKOFF, clock, "worker-1", meters)) {
            worker.poll();
        } // close() waits for the jobs the poll started, their outcome recorded
    }

    /** Polls until the condition holds, as the scheduler would, with a time limit. */
    private static void pollUntil(JobDispatcher worker, BooleanSupplier done) throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(60).toNanos();
        while (!done.getAsBoolean()) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("The jobs didn't finish in time");
            }
            worker.poll();
            Thread.sleep(5);
        }
    }

    private double failedTries(String outcome) {
        return meters.get("jobs.failed")
                .tags("type", "EMBED", "outcome", outcome)
                .counter()
                .count();
    }

    private int doneJobs() {
        return jdbc.sql("SELECT count(*) FROM job WHERE status = 'DONE'")
                .query(Integer.class)
                .single();
    }

    private List<String> lockedBy() {
        return jdbc.sql("SELECT DISTINCT locked_by FROM job")
                .query(String.class)
                .list();
    }

    /** The one job of a test, as far as these tests look at it. */
    private record Row(String status, int attempts, Instant runAfter, String lastError) {}

    private Row row() {
        return jdbc.sql("SELECT status, attempts, run_after, last_error FROM job")
                .query((rs, n) -> new Row(
                        rs.getString("status"),
                        rs.getInt("attempts"),
                        rs.getObject("run_after", OffsetDateTime.class).toInstant(),
                        rs.getString("last_error")))
                .single();
    }

    /** Fails its first {@code failures} calls as if Ollama were down, then works. */
    private static final class FlakyHandler implements JobHandler {

        private final int failures;

        private final AtomicInteger calls = new AtomicInteger();

        FlakyHandler(int failures) {
            this.failures = failures;
        }

        @Override
        public String type() {
            return "EMBED";
        }

        @Override
        public void handle(Job job) {
            if (calls.incrementAndGet() <= failures) {
                throw new IllegalStateException("Ollama is down");
            }
        }
    }

    /** Counts each job it runs and the most it ran at the same time; takes {@code work} per job. */
    private static final class CountingHandler implements JobHandler {

        private final String type;

        private final int concurrency;

        private final Map<Long, AtomicInteger> runs;

        private final Duration work;

        private final AtomicInteger running = new AtomicInteger();

        private final AtomicInteger mostAtOnce = new AtomicInteger();

        CountingHandler(String type, int concurrency, Map<Long, AtomicInteger> runs, Duration work) {
            this.type = type;
            this.concurrency = concurrency;
            this.runs = runs;
            this.work = work;
        }

        @Override
        public String type() {
            return type;
        }

        @Override
        public int concurrency() {
            return concurrency;
        }

        @Override
        public void handle(Job job) throws InterruptedException {
            int now = running.incrementAndGet();
            mostAtOnce.accumulateAndGet(now, Math::max);
            runs.computeIfAbsent(job.id(), id -> new AtomicInteger()).incrementAndGet();
            Thread.sleep(work);
            running.decrementAndGet();
        }
    }
}
