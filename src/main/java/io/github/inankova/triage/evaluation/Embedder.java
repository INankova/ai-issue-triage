package io.github.inankova.triage.evaluation;

import java.util.List;

/**
 * Turns texts into vectors, one per text, in the same order (P5.4, P5.6). The commands pass the llm gateway; tests pass a
 * stub, so an eval's logic is tested without a model.
 */
@FunctionalInterface
public interface Embedder {

    List<float[]> embed(List<String> texts);
}
