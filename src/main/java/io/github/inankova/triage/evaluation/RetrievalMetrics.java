package io.github.inankova.triage.evaluation;

import java.util.List;

/**
 * How well the search finds each duplicate's original (EVALUATION §3.2, ROADMAP P5.4).
 *
 * @param recallAt1 the share of pairs whose original came first
 * @param recallAt5 the share whose original was in the top 5, as many as the "Similar earlier issues" panel shows
 * @param recallAt10 the share whose original was in the top 10
 * @param mrr mean reciprocal rank: the average of 1 / rank, counting an original outside the top 10 as 0
 */
public record RetrievalMetrics(int pairs, double recallAt1, double recallAt5, double recallAt10, double mrr) {

    /** How many search results are looked at. */
    public static final int TOP_K = 10;

    /** @param ranks for each pair, the original's 1-based rank in the top {@value #TOP_K}, or 0 if it wasn't there */
    public static RetrievalMetrics of(List<Integer> ranks) {
        double reciprocalRanks =
                ranks.stream().mapToDouble(rank -> rank == 0 ? 0 : 1.0 / rank).sum();
        return new RetrievalMetrics(
                ranks.size(),
                Ratio.of(within(ranks, 1), ranks.size()),
                Ratio.of(within(ranks, 5), ranks.size()),
                Ratio.of(within(ranks, 10), ranks.size()),
                ranks.isEmpty() ? 0 : reciprocalRanks / ranks.size());
    }

    private static int within(List<Integer> ranks, int k) {
        return (int) ranks.stream().filter(rank -> rank >= 1 && rank <= k).count();
    }
}
