package io.github.inankova.triage.evaluation;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The retrieval eval (EVALUATION §3.2, ROADMAP P5.4): for each duplicate pair, where does the original rank among the
 * issues most similar to the duplicate? It embeds every document, then searches exactly, by cosine similarity, without
 * an index, so two embedding models are compared under the same search. Like the real search (P5.3), only issues created
 * before the duplicate count, never the duplicate itself.
 */
public final class RetrievalEval {

    private RetrievalEval() {}

    /**
     * An issue as the search sees it.
     *
     * @param text what gets embedded, such as {@code EmbeddingText.of(title, body)}
     */
    public record Document(int number, Instant createdAt, String text) {}

    /** Turns texts into vectors, one per text, in the same order: the llm gateway in the command, a stub in tests. */
    @FunctionalInterface
    public interface Embedder {
        List<float[]> embed(List<String> texts);
    }

    /** {@link #ranks(List, List, Embedder, String, String, int, int)} with the top {@value RetrievalMetrics#TOP_K}. */
    public static List<Integer> ranks(
            List<Document> documents,
            List<DuplicatePair> pairs,
            Embedder embedder,
            String queryPrefix,
            String documentPrefix,
            int batchSize) {
        return ranks(documents, pairs, embedder, queryPrefix, documentPrefix, batchSize, RetrievalMetrics.TOP_K);
    }

    /**
     * Ranks each pair's original.
     *
     * @param queryPrefix put in front of a duplicate's text when it is the query; some models, such as
     *     nomic-embed-text, are trained with one ({@code "search_query: "}). With the same prefix as documents, the
     *     duplicate's document vector is reused instead of embedding it again
     * @param documentPrefix put in front of every document's text, such as {@code "search_document: "}
     * @param batchSize texts per embedding call
     * @return for each pair, in order, the original's 1-based rank among the top {@code topK}, or 0 if it wasn't there
     *     (or if either issue isn't among the documents)
     */
    public static List<Integer> ranks(
            List<Document> documents,
            List<DuplicatePair> pairs,
            Embedder embedder,
            String queryPrefix,
            String documentPrefix,
            int batchSize,
            int topK) {
        List<float[]> documentVectors = embedAll(
                documents.stream()
                        .map(document -> documentPrefix + document.text())
                        .toList(),
                embedder,
                batchSize);
        Map<Integer, Integer> positionOf = new HashMap<>(); // issue number -> index in documents
        for (int i = 0; i < documents.size(); i++) {
            positionOf.put(documents.get(i).number(), i);
        }
        Map<Integer, float[]> queryVectors = queryVectors(
                documents, pairs, embedder, queryPrefix, documentPrefix, batchSize, documentVectors, positionOf);

        List<Integer> ranks = new ArrayList<>();
        for (DuplicatePair pair : pairs) {
            Integer duplicate = positionOf.get(pair.duplicate());
            if (duplicate == null || !positionOf.containsKey(pair.original())) {
                ranks.add(0);
                continue;
            }
            List<Integer> nearest = nearestEarlier(
                    documents, documentVectors, documents.get(duplicate), queryVectors.get(pair.duplicate()), topK);
            ranks.add(nearest.indexOf(pair.original()) + 1); // indexOf gives -1 when missing, so the rank is 0
        }
        return ranks;
    }

    /** The vector of each duplicate as a query. */
    private static Map<Integer, float[]> queryVectors(
            List<Document> documents,
            List<DuplicatePair> pairs,
            Embedder embedder,
            String queryPrefix,
            String documentPrefix,
            int batchSize,
            List<float[]> documentVectors,
            Map<Integer, Integer> positionOf) {
        List<Integer> duplicates = pairs.stream()
                .map(DuplicatePair::duplicate)
                .filter(positionOf::containsKey)
                .distinct()
                .toList();
        Map<Integer, float[]> vectors = new HashMap<>();
        if (queryPrefix.equals(documentPrefix)) {
            duplicates.forEach(number -> vectors.put(number, documentVectors.get(positionOf.get(number))));
            return vectors;
        }
        List<float[]> embedded = embedAll(
                duplicates.stream()
                        .map(number -> queryPrefix
                                + documents.get(positionOf.get(number)).text())
                        .toList(),
                embedder,
                batchSize);
        for (int i = 0; i < duplicates.size(); i++) {
            vectors.put(duplicates.get(i), embedded.get(i));
        }
        return vectors;
    }

    /** The numbers of the {@code topK} documents created before {@code query} that are most similar to it. */
    private static List<Integer> nearestEarlier(
            List<Document> documents, List<float[]> vectors, Document query, float[] queryVector, int topK) {
        record Scored(int number, double similarity) {}
        List<Scored> scored = new ArrayList<>();
        for (int i = 0; i < documents.size(); i++) {
            Document candidate = documents.get(i);
            if (candidate.createdAt().isBefore(query.createdAt()) && candidate.number() != query.number()) {
                scored.add(new Scored(candidate.number(), dot(queryVector, vectors.get(i))));
            }
        }
        return scored.stream()
                .sorted(Comparator.comparingDouble(Scored::similarity).reversed())
                .limit(topK)
                .map(Scored::number)
                .toList();
    }

    /** Embeds the texts {@code batchSize} at a time and scales each vector to length 1. */
    private static List<float[]> embedAll(List<String> texts, Embedder embedder, int batchSize) {
        List<float[]> vectors = new ArrayList<>();
        for (int from = 0; from < texts.size(); from += batchSize) {
            embedder.embed(texts.subList(from, Math.min(from + batchSize, texts.size())))
                    .forEach(vector -> vectors.add(normalized(vector)));
        }
        return vectors;
    }

    /**
     * The same direction with length 1, so a dot product of two such vectors is their cosine similarity: {@code
     * cos = a·b / (|a| |b|)}, and both lengths are 1.
     */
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
