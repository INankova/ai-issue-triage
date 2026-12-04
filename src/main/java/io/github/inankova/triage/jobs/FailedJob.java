package io.github.inankova.triage.jobs;

import java.time.Instant;

/**
 * A job whose last try failed, for the admin page (ROADMAP P6.2): either dead, or waiting for its next try.
 *
 * @param attempts the tries so far
 * @param maxAttempts how many tries it may have in all
 * @param lastError the exception of the last try, such as {@code IllegalStateException: Ollama is down}
 * @param runAfter when a waiting job is tried next; not used for a dead job
 * @param updatedAt when the last try failed
 */
public record FailedJob(
        long id,
        String type,
        String idempotencyKey,
        JobStatus status,
        int attempts,
        int maxAttempts,
        String lastError,
        Instant runAfter,
        Instant updatedAt) {

    /** Whether nobody runs it again unless someone asks to. */
    public boolean dead() {
        return status == JobStatus.DEAD;
    }
}
