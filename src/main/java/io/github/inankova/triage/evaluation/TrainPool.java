package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.issues.Category;
import io.github.inankova.triage.similarity.EmbeddingText;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The train pool's issues with their embeddings, searchable by similarity (ROADMAP P5.6): the kNN baseline votes with
 * the nearest ones, and the few-shot prompt shows them as examples. Only train-pool issues are in it, never dev or test
 * (EVALUATION §5), and the search is exact, by cosine similarity, like the retrieval eval (P5.4).
 */
public final class TrainPool {

    private final List<Example> examples;

    /** One per example, in the same order, scaled to length 1 so that a dot product is the cosine similarity. */
    private final List<float[]> vectors;

    private final Embedder embedder;

    private TrainPool(List<Example> examples, List<float[]> vectors, Embedder embedder) {
        this.examples = examples;
        this.vectors = vectors;
        this.embedder = embedder;
    }

    /**
     * A train-pool issue with the category its maintainers' labels give it.
     *
     * @param body may be {@code null}
     */
    public record Example(int number, Category category, String title, String body) {}

    /** An example and how similar it is to the issue searched for: 1 for the same direction, 0 for unrelated. */
    public record Neighbour(Example example, double similarity) {}

    /** Embeds every example's {@link EmbeddingText}, {@code batchSize} texts per call. */
    public static TrainPool of(List<Example> examples, Embedder embedder, int batchSize) {
        List<float[]> vectors = new ArrayList<>();
        for (int from = 0; from < examples.size(); from += batchSize) {
            List<String> texts = examples.subList(from, Math.min(from + batchSize, examples.size())).stream()
                    .map(example -> EmbeddingText.of(example.title(), example.body()))
                    .toList();
            embedder.embed(texts).forEach(vector -> vectors.add(normalized(vector)));
        }
        return new TrainPool(List.copyOf(examples), vectors, embedder);
    }

    public int size() {
        return examples.size();
    }

    /** The {@code k} examples most similar to the issue, most similar first. Embeds the issue with one call. */
    public List<Neighbour> nearest(IssueText issue, int k) {
        float[] query = normalized(embedder.embed(List.of(EmbeddingText.of(issue.title(), issue.body())))
                .getFirst());
        List<Neighbour> scored = new ArrayList<>();
        for (int i = 0; i < examples.size(); i++) {
            scored.add(new Neighbour(examples.get(i), dot(query, vectors.get(i))));
        }
        return scored.stream()
                .sorted(Comparator.comparingDouble(Neighbour::similarity).reversed())
                .limit(k)
                .toList();
    }

    /** The same direction with length 1: then {@code cos = a·b / (|a| |b|)} is just {@code a·b}. */
    private static float[] normalized(float[] vector) {
        double length = Math.sqrt(dot(vector, vector));
        float[] unit = new float[vector.length];
        for (int i = 0; i < vector.length; i++) {
            unit[i] = length == 0 ? 0 : (float) (vector[i] / length);
        }
        return unit;
    }

    private static double dot(float[] a, float[] b) {
        double sum = 0;
        for (int i = 0; i < a.length; i++) {
            sum += a[i] * b[i];
        }
        return sum;
    }
}
