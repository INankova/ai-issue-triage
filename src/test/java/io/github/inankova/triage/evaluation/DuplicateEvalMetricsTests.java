package io.github.inankova.triage.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import io.github.inankova.triage.evaluation.DuplicateEvalMetrics.JudgedCase;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Precision and recall of the duplicate judge's final decisions (EVALUATION §3.2, ROADMAP P5.5). */
class DuplicateEvalMetricsTests {

    @Test
    void countsRightAndWrongDecisionsOnDuplicatesAndOnIssuesWithoutOne() {
        List<JudgedCase> cases = List.of(
                // Four duplicates, whose original is #1:
                new JudgedCase(1, true, 1), // found: a true positive
                new JudgedCase(1, true, 2), // picked the wrong candidate: a false positive and a miss
                new JudgedCase(1, true, null), // said "not a duplicate" although #1 was a candidate: a miss
                new JudgedCase(1, false, null), // #1 wasn't among the candidates, so the judge couldn't find it
                // Four issues without a known duplicate:
                new JudgedCase(null, false, null),
                new JudgedCase(null, false, null),
                new JudgedCase(null, false, null),
                new JudgedCase(null, false, 3)); // called a duplicate wrongly: a false positive

        DuplicateEvalMetrics metrics = DuplicateEvalMetrics.of(cases);

        assertThat(metrics.duplicates()).isEqualTo(4);
        assertThat(metrics.nonDuplicates()).isEqualTo(4);
        assertThat(metrics.truePositives()).isEqualTo(1);
        assertThat(metrics.falsePositives()).isEqualTo(2);
        assertThat(metrics.precision()).isCloseTo(1.0 / 3, within(1e-12)); // 1 of 3 "duplicate" decisions right
        assertThat(metrics.recall()).isEqualTo(0.25); // 1 of 4 duplicates found
        assertThat(metrics.retrievedOriginal()).isEqualTo(0.75); // the most the judge could have found
        assertThat(metrics.recallWhenRetrieved()).isCloseTo(1.0 / 3, within(1e-12));
        assertThat(metrics.falsePositiveRate()).isEqualTo(0.25); // 1 of 4 non-duplicates called a duplicate
    }

    @Test
    void estimatesPrecisionAtTheRealShareOfDuplicates() {
        // A balanced sample flatters precision: in the real data only a few percent of issues are duplicates.
        DuplicateEvalMetrics metrics = DuplicateEvalMetrics.of(List.of(
                new JudgedCase(1, true, 1),
                new JudgedCase(1, true, null), // recall 0.5
                new JudgedCase(null, false, null),
                new JudgedCase(null, false, null),
                new JudgedCase(null, false, null),
                new JudgedCase(null, false, 9))); // false-positive rate 0.25

        // At a 10% share: 0.5 × 0.1 / (0.5 × 0.1 + 0.25 × 0.9) = 0.05 / 0.275
        assertThat(metrics.precisionAtShare(0.1)).isCloseTo(0.05 / 0.275, within(1e-12));
    }

    @Test
    void isAllZeroForNoCases() {
        DuplicateEvalMetrics metrics = DuplicateEvalMetrics.of(List.of());

        assertThat(metrics.precision()).isZero();
        assertThat(metrics.recall()).isZero();
        assertThat(metrics.precisionAtShare(0.036)).isZero();
    }
}
