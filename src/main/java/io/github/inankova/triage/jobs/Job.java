package io.github.inankova.triage.jobs;

/**
 * A job a worker claimed from the queue (DESIGN §11): what to do, and how many times it has been tried.
 *
 * @param id the row in the {@code job} table
 * @param type which handler runs it, such as {@code EMBED}
 * @param payload the handler's input as JSON, such as {@code {"issueId": 42}}
 * @param attempts the tries so far, this one included: 1 the first time
 * @param maxAttempts after this many failed tries the job is {@code DEAD} and nobody runs it again
 */
public record Job(long id, String type, String payload, int attempts, int maxAttempts) {}
