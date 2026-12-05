package io.github.inankova.triage.llm;

/**
 * The gateway refused a chat call without sending it (P6.5): the circuit breaker is open after repeated failures, or
 * the rate limiter had no permit in time. Nothing reached the model, so nothing is logged in {@code llm_call} and
 * nothing is spent.
 *
 * <p>It isn't an {@link LlmException}, which stands for one failed call: callers that note a failed call and carry on,
 * such as an eval run, stop here instead of filling their report with calls that were never made. A job fails and is
 * tried again after its backoff, by which time the circuit may be closed again.
 */
public class LlmUnavailableException extends RuntimeException {

    public LlmUnavailableException(String message) {
        super(message);
    }
}
