package io.github.inankova.triage.llm;

/** A model call that failed, for example because Ollama isn't running. The failure is already in {@code llm_call}. */
public class LlmException extends RuntimeException {

    private final long callId;

    public LlmException(String message, long callId, Throwable cause) {
        super(message, cause);
        this.callId = callId;
    }

    /** The id of the logged call in {@code llm_call}. */
    public long callId() {
        return callId;
    }
}
