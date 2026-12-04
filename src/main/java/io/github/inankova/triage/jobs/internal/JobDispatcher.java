package io.github.inankova.triage.jobs.internal;

import io.github.inankova.triage.jobs.Job;
import io.github.inankova.triage.jobs.JobHandler;
import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * The workers of one app instance (DESIGN §11, ROADMAP P6.1). Each {@link #poll()} claims as many due jobs of each type
 * as that type has free slots, and runs each job on its own virtual thread. A semaphore per type keeps at most
 * {@link JobHandler#concurrency()} of its jobs running at once, so that, for example, a local model isn't sent fifty
 * requests together. Several instances can share one queue: the claim makes sure each job goes to one of them.
 */
class JobDispatcher implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(JobDispatcher.class);

    /** A handler and its free slots: one permit for each job of its type that may still start. */
    private record HandlerSlots(JobHandler handler, Semaphore free) {}

    private final JobStore store;

    private final List<HandlerSlots> handlers;

    private final Clock clock;

    private final String workerId;

    private final ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor();

    /**
     * @param workerId stored in {@code locked_by} for each job this dispatcher claims
     * @throws IllegalArgumentException if two handlers run the same type, or one has a concurrency below 1
     */
    JobDispatcher(JobStore store, List<JobHandler> handlers, Clock clock, String workerId) {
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
        this.clock = clock;
        this.workerId = workerId;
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

    /** Runs one job, records how it ended and frees its slot. */
    private void run(HandlerSlots slots, Job job) {
        try {
            slots.handler().handle(job);
            store.complete(job.id(), clock.instant());
        } catch (Exception e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt(); // keep the flag for whoever stopped the thread
            }
            String error = e.getMessage() == null
                    ? e.getClass().getSimpleName()
                    : e.getClass().getSimpleName() + ": " + e.getMessage();
            log.warn(
                    "Job {} ({}) failed on try {} of {}: {}",
                    job.id(),
                    job.type(),
                    job.attempts(),
                    job.maxAttempts(),
                    error);
            store.fail(job, error, clock.instant());
        } finally {
            slots.free().release();
        }
    }

    /** Stops starting jobs and waits for the running ones to finish. Spring calls it when the app stops. */
    @Override
    public void close() {
        threads.close();
    }
}
