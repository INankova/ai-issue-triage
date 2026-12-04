package io.github.inankova.triage.llm;

import java.time.Duration;
import java.util.List;

/**
 * The vectors an embedding model made for a batch of texts, and what the call used (ROADMAP P5.1).
 *
 * @param callId the id of the row in {@code llm_call}
 * @param vectors one per text, in the order of the texts; arrays, so two equal-looking records aren't {@code equals}
 * @param model the model that made them, such as {@code all-MiniLM-L6-v2}
 * @param inputTokens as the provider reports them; the in-process ONNX model reports none, so 0
 */
public record LlmEmbeddings(long callId, List<float[]> vectors, String model, int inputTokens, Duration latency) {}
