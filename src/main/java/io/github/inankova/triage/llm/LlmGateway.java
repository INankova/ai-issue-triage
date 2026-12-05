package io.github.inankova.triage.llm;

import java.util.List;

/**
 * The only way the rest of the app talks to a language model (ADR-0004, DESIGN §6.2). Behind it sits Spring AI with
 * whichever provider the profile picks: Ollama on {@code local}, a hosted model on {@code cloud}. Every call is logged
 * in {@code llm_call} with its tokens, cost and latency, whether it worked or not.
 */
public interface LlmGateway {

    /**
     * Sends one chat request and waits for the answer. A call over the rate limit, if one is set, first waits for its
     * turn (P6.5).
     *
     * @throws LlmException if the model can't be reached or fails; the failed call is logged first
     * @throws LlmUnavailableException if the call was refused without being sent: the circuit breaker is open after
     *     repeated failures, or no rate limit permit came in time
     */
    LlmResponse chat(LlmRequest request);

    /**
     * Turns texts into vectors with the embedding model, in one call for the whole batch (P5.1). The call is logged
     * like a chat call and counts against the daily budget.
     *
     * @param purpose what the vectors are for, such as {@code embedding}
     * @return one vector per text, in the same order
     * @throws LlmException if the model fails; the failed call is logged first
     * @throws IllegalStateException if no embedding model is configured ({@code spring.ai.model.embedding=none})
     */
    LlmEmbeddings embed(String purpose, List<String> texts);
}
