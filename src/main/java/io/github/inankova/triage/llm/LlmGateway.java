package io.github.inankova.triage.llm;

/**
 * The only way the rest of the app talks to a language model (ADR-0004, DESIGN §6.2). Behind it sits Spring AI with
 * whichever provider the profile picks: Ollama on {@code local}, a hosted model on {@code cloud}. Every call is logged
 * in {@code llm_call} with its tokens, cost and latency, whether it worked or not.
 */
public interface LlmGateway {

    /**
     * Sends one chat request and waits for the answer.
     *
     * @throws LlmException if the model can't be reached or fails; the failed call is logged first
     */
    LlmResponse chat(LlmRequest request);
}
