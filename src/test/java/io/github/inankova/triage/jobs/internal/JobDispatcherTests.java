package io.github.inankova.triage.jobs.internal;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.inankova.triage.TestcontainersConfiguration;
import io.github.inankova.triage.jobs.Job;
import io.github.inankova.triage.jobs.JobHandler;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Workers running jobs on virtual threads against the real database (ROADMAP P6.1). No test transaction: the workers'
 * threads must see the enqueued jobs, so every statement commits, and the table is emptied after each test.
 */
@DataJpaTest
@Import(TestcontainersConfiguration.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JobDispatcherTests {

    private final JdbcClient jdbc;

    private final JobStore store;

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
            workers.add(new JobDispatcher(store, List.of(handler), Clock.systemUTC(), "worker-" + w));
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
        JobDispatcher worker = new JobDispatcher(store, List.of(handler), Clock.systemUTC(), "worker-1");

        pollUntil(worker, () -> doneJobs() == 30);
        worker.close();

        assertThat(handler.mostAtOnce.get()).isEqualTo(3); // in parallel, but never more than 3
        assertThat(runs).hasSize(30);
    }

    @Test
    void putsAJobBackWhenItsHandlerFails() throws Exception {
        store.enqueue("EMBED", "{}", "embed:1", Instant.now());
        JobHandler failing = new JobHandler() {
            @Override
            public String type() {
                return "EMBED";
            }

            @Override
            public void handle(Job job) {
                throw new IllegalStateException("Ollama is down");
            }
        };
        JobDispatcher worker = new JobDispatcher(store, List.of(failing), Clock.systemUTC(), "worker-1");

        worker.poll();
        worker.close(); // waits for the running job

        assertThat(jdbc.sql("SELECT status || ' ' || last_error FROM job")
                        .query(String.class)
                        .single())
                .isEqualTo("PENDING IllegalStateException: Ollama is down");
    }

    /** Polls until the condition holds, as the scheduler would, with a time limit. */
    private static void pollUntil(JobDispatcher worker, java.util.function.BooleanSupplier done)
            throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(60).toNanos();
        while (!done.getAsBoolean()) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("The jobs didn't finish in time");
            }
            worker.poll();
            Thread.sleep(5);
        }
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
