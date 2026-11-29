package io.github.inankova.triage.evaluation;

import static io.github.inankova.triage.issues.Category.BUG;
import static io.github.inankova.triage.issues.Category.QUESTION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The coverage curve and coverage at a target precision (EVALUATION §3.1, DESIGN §8.5), checked by hand.
 *
 * <p>The example: six issues, from the most to the least confident prediction.
 *
 * <pre>
 * confidence   0.9    0.9    0.8    0.8    0.6    0.3
 * right?       yes    yes    yes    no     yes    no
 * </pre>
 *
 * <p>Accepting every prediction at or above a threshold gives:
 *
 * <pre>
 * threshold   accepted   coverage   precision
 * 0.9         2          2/6        2/2 = 1.0
 * 0.8         4          4/6        3/4 = 0.75
 * 0.6         5          5/6        4/5 = 0.8
 * 0.3         6          6/6        4/6
 * </pre>
 */
class CoverageCurveTests {

    private static final List<EvalOutcome> EXAMPLE = List.of(
            outcome(1, 0.9, true),
            outcome(2, 0.3, false),
            outcome(3, 0.8, true),
            outcome(4, 0.6, true),
            outcome(5, 0.8, false),
            outcome(6, 0.9, true));

    @Test
    void hasOnePointForEachDistinctConfidenceFromHighToLow() {
        CoverageCurve curve = CoverageCurve.of(EXAMPLE);

        assertThat(curve.points())
                .extracting(CoveragePoint::threshold, CoveragePoint::accepted, CoveragePoint::correct)
                .containsExactly(tuple(0.9, 2, 2), tuple(0.8, 4, 3), tuple(0.6, 5, 4), tuple(0.3, 6, 4));
        CoveragePoint second = curve.points().get(1);
        assertThat(second.coverage()).isEqualTo(4.0 / 6);
        assertThat(second.precision()).isEqualTo(0.75);
    }

    @Test
    void findsTheLargestCoverageThatKeepsTheTargetPrecision() {
        CoverageCurve curve = CoverageCurve.of(EXAMPLE);

        // At 95% only the 0.9 threshold is good enough: a third of the issues can be auto-accepted.
        assertThat(curve.bestAt(0.95)).map(CoveragePoint::threshold).contains(0.9);
        assertThat(curve.coverageAt(0.95)).isEqualTo(2.0 / 6);
        // At 75% precision dips at 0.8 and recovers at 0.6; the lowest threshold that still reaches 75% wins.
        assertThat(curve.bestAt(0.75)).map(CoveragePoint::threshold).contains(0.6);
        assertThat(curve.coverageAt(0.75)).isEqualTo(5.0 / 6);
    }

    @Test
    void countsExactlyTheTargetPrecisionAsReachingIt() {
        // 19 right and 1 wrong at the same confidence: precision 19/20, exactly 95%.
        List<EvalOutcome> outcomes = new ArrayList<>();
        for (int i = 1; i <= 20; i++) {
            outcomes.add(outcome(i, 0.7, i != 20));
        }

        assertThat(CoverageCurve.of(outcomes).coverageAt(0.95)).isEqualTo(1.0);
    }

    @Test
    void givesNoCoverageWhenEvenTheMostConfidentPredictionsMissTheTarget() {
        CoverageCurve curve = CoverageCurve.of(List.of(outcome(1, 0.9, false), outcome(2, 0.5, true)));

        assertThat(curve.bestAt(0.95)).isEmpty();
        assertThat(curve.coverageAt(0.95)).isZero();
    }

    @Test
    void isEmptyForAnEmptyRun() {
        assertThat(CoverageCurve.of(List.of()).points()).isEmpty();
        assertThat(CoverageCurve.of(List.of()).coverageAt(0.95)).isZero();
    }

    private static EvalOutcome outcome(int number, double confidence, boolean right) {
        return new EvalOutcome(number, BUG, right ? BUG : QUESTION, confidence);
    }
}
