package io.github.inankova.triage.evaluation;

import java.time.Instant;
import java.util.List;

/**
 * Everything one eval run measured: the metrics, the coverage curve and each issue's outcome. Issue numbers only, never
 * issue text.
 *
 * @param dataset which dataset was used, for example {@code classification-v1-dev}; only runs on the same dataset can
 *     be compared (EVALUATION §6)
 * @param coverageAt95 the share of issues that can be auto-accepted at 95% precision (EVALUATION §3.1)
 */
public record EvalReport(
        String dataset,
        String classifier,
        Instant startedAt,
        ClassificationMetrics metrics,
        CoverageCurve coverage,
        double coverageAt95,
        List<EvalOutcome> outcomes) {

    /** The precision that auto-accepted results must keep (DESIGN §8.5). */
    public static final double TARGET_PRECISION = 0.95;

    public static EvalReport of(String dataset, String classifier, Instant startedAt, List<EvalOutcome> outcomes) {
        CoverageCurve coverage = CoverageCurve.of(outcomes);
        return new EvalReport(
                dataset,
                classifier,
                startedAt,
                ClassificationMetrics.of(outcomes),
                coverage,
                coverage.coverageAt(TARGET_PRECISION),
                List.copyOf(outcomes));
    }
}
