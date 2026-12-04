package io.github.inankova.triage.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import org.junit.jupiter.api.Test;

/** recall@k and MRR over the duplicate pairs (EVALUATION §3.2, ROADMAP P5.4). */
class RetrievalMetricsTests {

    @Test
    void countsWhereTheOriginalRankedAndAveragesOneOverItsRank() {
        // Four pairs: the original came 1st, 3rd, 7th, and not in the top 10 at all (0).
        RetrievalMetrics metrics = RetrievalMetrics.of(List.of(1, 3, 7, 0));

        assertThat(metrics.pairs()).isEqualTo(4);
        assertThat(metrics.recallAt1()).isEqualTo(0.25); // 1 of 4
        assertThat(metrics.recallAt5()).isEqualTo(0.5); // 1st and 3rd
        assertThat(metrics.recallAt10()).isEqualTo(0.75); // and 7th
        assertThat(metrics.mrr()).isCloseTo((1 + 1.0 / 3 + 1.0 / 7 + 0) / 4, within(1e-12));
    }

    @Test
    void isAllZeroForNoPairs() {
        assertThat(RetrievalMetrics.of(List.of())).isEqualTo(new RetrievalMetrics(0, 0, 0, 0, 0));
    }
}
