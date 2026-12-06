package io.github.inankova.triage.jobs.internal;

import io.github.inankova.triage.jobs.Job;
import io.github.inankova.triage.jobs.JobHandler;
import io.github.inankova.triage.jobs.JobLogContext;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * The workers of one app instance (DESIGN §11, ROADMAP P6.1 and P6.2). Each {@link #poll()} claims as many due jobs of
 * each type as that type has free slots, and runs each job on its own virtual thread. A semaphore per type keeps at
 * most {@link JobHandler#concurrency()} of its jobs running at once, so that, for example, a local model isn't sent
 * fifty requests together. Several instances can share one queue: the claim makes sure each job goes to one of them.
 *
 * <p>A failed job is tried again after a wait that grows with each try ({@link Backoff}); after its last try it is DEAD.
 */
class JobDispatcher implements AutoCloseable {

    /**
     * After how long a RUNNING job counts as abandoned by its worker. Far longer than any job should take: a model call
     * gives up after 30 seconds (the HTTP read timeout) and the gateway makes at most two.
     */
    static final Duration STALE_AFTER = Duration.ofMinutes(10);

    private static final Logger log = LoggerFactory.getLogger(JobDispatcher.class);

    /** A handler and its free slots: one permit for each job of its type that may still start. */
    private record HandlerSlots(JobHandler handler, Semaphore free) {}

    private final JobStore store;

    private final List<HandlerSlots> handlers;

    private final Backoff backoff;

    private final Clock clock;

    private final String workerId;

    private final MeterRegistry meters;

    private final ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor();

    /**
     * @param workerId stored in {@code locked_by} for each job this dispatcher claims
     * @param meters where {@code jobs.failed} is counted (DESIGN §15)
     * @throws IllegalArgumentException if two handlers run the same type, or one has a concurrency below 1
     */
    JobDispatcher(
            JobStore store,
            List<JobHandler> handlers,
            Backoff backoff,
            Clock clock,
            String workerId,
            MeterRegistry meters) {
        Set<String> types = new HashSet<>();
        for (JobHandler handler : handlers) {
            if (!types.add(handler.type())) {
                throw new IllegalArgumentException("Two handlers for job type " + handler.type());
            }
            if (handler.concurrency() < 1) {
                throw new IllegalArgumentException(
                        "The concurrency of " + handler.type() + " must be at least 1, not " + handler.concurrency());
            }
        }
        this.store = store;
        this.handlers = handlers.stream()
                .map(handler -> new HandlerSlots(handler, new Semaphore(handler.concurrency())))
                .toList();
        this.backoff = backoff;
        this.clock = clock;
        this.workerId = workerId;
        this.meters = meters;
    }

    /** Claims and starts due jobs, and returns without waiting for them. In the app the scheduler calls it every second. */
    @Scheduled(fixedDelay = 1, timeUnit = TimeUnit.SECONDS)
    void poll() {
        if (threads.isShutdown()) {
            return; // the app is stopping: start nothing new
        }
        for (HandlerSlots slots : handlers) {
            int free = slots.free().drainPermits(); // takes every free slot; those not needed go back below
            if (free == 0) {
                continue; // as many jobs of this type running as allowed
            }
            List<Job> jobs;
            try {
                jobs = store.claim(slots.handler().type(), free, workerId, clock.instant());
            } catch (RuntimeException e) {
                slots.free().release(free); // the database didn't answer: nothing was claimed
                throw e;
            }
            slots.free().release(free - jobs.size());
            for (Job job : jobs) {
                threads.execute(() -> run(slots, job)); // a new virtual thread for each job
            }
        }
    }

    /**
     * Takes back the jobs that have been RUNNING for longer than {@link #STALE_AFTER}, from whichever worker: their
     * worker has most likely stopped. Every instance does it; the database lets only one take back each job.
     */
    @Scheduled(fixedDelay = 1, timeUnit = TimeUnit.MINUTES)
    void recoverStale() {
        Instant now = clock.instant();
        int released = store.releaseStale(now.minus(STALE_AFTER), now);
        if (released > 0) {
            log.warn("Took back {} job(s) that were RUNNING for over {} minutes", released, STALE_AFTER.toMinutes());
        }
    }

    /** Runs one job, records how it ended and frees its slot. */
    private void run(HandlerSlots slots, Job job) {
        MDC.put(JobLogContext.JOB_ID, String.valueOf(job.id())); // on every log line of this job, its handler's too
        try {
            slots.handler().handle(job);
            if (!store.complete(job, clock.instant())) {
                log.warn("Job {} ({}) finished after it was taken back; it will run again", job.id(), job.type());
            }
        } catch (Exception e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt(); // keep the flag for whoever stopped the thread
            }
            recordFailure(job, e);
        } finally {
            slots.free().release();
            MDC.clear(); // the job id and whatever the handler added, such as the issue
        }
    }

    /** Puts the job back for a later try, or marks it DEAD if this was its last. */
    private void recordFailure(Job job, Exception e) {
        String error = e.getMessage() == null
                ? e.getClass().getSimpleName()
                : e.getClass().getSimpleName() + ": " + e.getMessage();
        Instant now = clock.instant();
        boolean triedAgain = job.attempts() < job.maxAttempts();
        Counter.builder("jobs.failed")
                .description("Failed job tries, by job type and whether the job will be tried again")
                .tags("type", job.type(), "outcome", triedAgain ? "retry" : "dead")
                .register(meters)
                .increment();
        if (triedAgain) {
            Instant next = now.plus(backoff.delay(job.attempts()));
            log.warn(
                    "Job {} ({}) failed on try {} of {}, next try at {}: {}",
                    job.id(),
                    job.type(),
                    job.attempts(),
                    job.maxAttempts(),
                    next,
                    error);
            store.retry(job, error, next, now);
        } else {
            log.error(
                    "Job {} ({}) failed on its last try ({}) and is dead: {}",
                    job.id(),
                    job.type(),
                    job.attempts(),
                    error);
            store.markDead(job, error, now);
        }
    }

    /** Stops starting jobs and waits for the running ones to finish. Spring calls it when the app stops. */
    @Override
    public void close() {
        threads.close();
    }
}
