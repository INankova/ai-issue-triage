package io.github.inankova.triage.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.inankova.triage.evaluation.RetrievalEval.Document;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Ranking each duplicate's original among the earlier issues, with a stubbed embedder (ROADMAP P5.4). Every text maps
 * to a known two-number vector, so the cosine similarities are easy to work out: (1, 0) against (1, 0.1) is 0.995,
 * against (1, 1) 0.707, and against (0, 1) 0.
 */
class RetrievalEvalTests {

    /** Each text the stubbed embedder was asked for, call by call. */
    private final List<List<String>> calls = new ArrayList<>();

    private final Map<String, float[]> vectors = Map.of(
            "older close", new float[] {1, 0.1f},
            "older far", new float[] {1, 1},
            "older unrelated", new float[] {0, 1},
            "the duplicate", new float[] {1, 0},
            "newer identical", new float[] {1, 0});

    private final List<Document> documents = List.of(
            document(1, "2024-01-01", "older close"),
            document(2, "2024-02-01", "older far"),
            document(3, "2024-03-01", "older unrelated"),
            document(10, "2025-01-01", "the duplicate"),
            document(20, "2025-02-01", "newer identical"));

    @Test
    void ranksTheOriginalAmongEarlierIssuesMostSimilarFirst() {
        List<Integer> ranks = RetrievalEval.ranks(
                documents,
                List.of(
                        new DuplicatePair(10, 1, DuplicateRule.DUPLICATE_OF), // the closest earlier issue: 1st
                        new DuplicatePair(10, 3, DuplicateRule.DUPLICATE_OF)), // the least similar: 3rd
                this::embed,
                "",
                "",
                10);

        // #20 is identical but newer, and #10 is the duplicate itself: neither counts.
        assertThat(ranks).containsExactly(1, 3);
    }

    @Test
    void countsAnOriginalBeyondTheTopKAsNotFound() {
        List<Integer> ranks = RetrievalEval.ranks(
                documents, List.of(new DuplicatePair(10, 3, DuplicateRule.DUPLICATE_OF)), this::embed, "", "", 10, 2);

        assertThat(ranks).containsExactly(0); // 3rd, but only the top 2 were kept
    }

    @Test
    void embedsDocumentsInBatchesAndReusesTheirVectorsForQueriesWithoutAPrefix() {
        RetrievalEval.ranks(
                documents, List.of(new DuplicatePair(10, 1, DuplicateRule.DUPLICATE_OF)), this::embed, "", "", 2);

        assertThat(calls).hasSize(3); // 5 documents, 2 per call; no extra call for the query
        assertThat(calls.getFirst()).containsExactly("older close", "older far");
    }

    @Test
    void embedsQueriesAgainWhenTheyNeedTheirOwnPrefix() {
        // nomic-embed-text wants "search_query: " in front of a query and "search_document: " in front of a document.
        RetrievalEval.ranks(
                documents,
                List.of(new DuplicatePair(10, 1, DuplicateRule.DUPLICATE_OF)),
                texts -> embed(
                        texts.stream()
                                .map(text -> text.substring(text.indexOf(": ") + 2))
                                .toList(),
                        texts),
                "search_query: ",
                "search_document: ",
                10);

        assertThat(calls.getFirst()).allMatch(text -> text.startsWith("search_document: "));
        assertThat(calls.getLast()).containsExactly("search_query: the duplicate");
    }

    private List<float[]> embed(List<String> texts) {
        return embed(texts, texts);
    }

    /** Looks up {@code keys} and records {@code asked} as the call. */
    private List<float[]> embed(List<String> keys, List<String> asked) {
        calls.add(asked);
        return keys.stream().map(vectors::get).toList();
    }

    private static Document document(int number, String createdOn, String text) {
        return new Document(number, Instant.parse(createdOn + "T00:00:00Z"), text);
    }
}
