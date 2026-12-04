package io.github.inankova.triage.llm.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The embedding model's names for {@code llm_call}, from {@code triage.llm.embedding.*} (ROADMAP P5.1). Spring AI picks
 * the model itself ({@code spring.ai.model.embedding}); these only say how to log it. It runs in process and costs
 * nothing, so there is no price.
 *
 * @param provider written to {@code llm_call.provider}, such as {@code transformers}
 * @param model logged when the model doesn't name itself, as the in-process ONNX model doesn't
 */
@ConfigurationProperties("triage.llm.embedding")
public record EmbeddingProperties(String provider, String model) {

    public EmbeddingProperties {
        provider = provider == null ? "unknown" : provider;
        model = model == null ? "unknown" : model;
    }
}
