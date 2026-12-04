package io.github.inankova.triage.jobs;

/**
 * Queues work for the background workers (DESIGN §11, ROADMAP P6.3). A module queues a job here and runs it in its own
 * {@link JobHandler} of the same type.
 */
public interface JobQueue {

    /**
     * Adds a job that is due now, unless a job with this idempotency key exists already, whatever its status. It joins
     * the caller's transaction if there is one, so a job queued with a domain change is stored with it or not at all.
     *
     * @param type the job type, which picks the {@link JobHandler}
     * @param payload the handler's input as JSON
     * @param idempotencyKey names the work, such as {@code embed:42:<content hash>}: the same work is queued only once
     * @return whether the job was added; {@code false} when the key was queued before
     */
    boolean enqueue(String type, String payload, String idempotencyKey);
}
