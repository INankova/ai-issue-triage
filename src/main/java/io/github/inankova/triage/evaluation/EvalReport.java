package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.llm.LlmUsageSummary;
import java.time.Instant;
import java.util.List;

/**
 * Everything one eval run measured: the metrics, the coverage curve, how usable the outputs were, what the model calls
 * used, and each issue's outcome. Issue numbers only, never issue text.
 *
 * @param dataset which dataset was used, for example {@code classification-v1-dev}; only runs on the same dataset can
 *     be compared (EVALUATION §6)
 * @param coverageAt95 the share of issues that can be auto-accepted at 95% precision (EVALUATION §3.1)
 * @param validAfterRetry issues whose first model answer was invalid but the retry fixed
 * @param invalid issues whose model answer stayed invalid
 * @param callFailed issues whose model call failed
 * @param usage what the model calls used, or {@code null} for a classifier that calls no model
 */
public record EvalReport(
        String dataset,
        String classifier,
        Instant startedAt,
        ClassificationMetrics metrics,
        CoverageCurve coverage,
        double coverageAt95,
        int validAfterRetry,
        int invalid,
        int callFailed,
        LlmUsageSummary usage,
        List<EvalOutcome> outcomes) {

    /** The precision that auto-accepted results must keep (DESIGN §8.5). */
    public static final double TARGET_PRECISION = 0.95;

    /** A run of a classifier that calls no model, such as a baseline. */
    public static EvalReport of(String dataset, String classifier, Instant startedAt, List<EvalOutcome> outcomes) {
        return of(dataset, classifier, startedAt, outcomes, null);
    }

    public static EvalReport of(
            String dataset, String classifier, Instant startedAt, List<EvalOutcome> outcomes, LlmUsageSummary usage) {
        CoverageCurve coverage = CoverageCurve.of(outcomes);
        return new EvalReport(
                dataset,
                classifier,
                startedAt,
                ClassificationMetrics.of(outcomes),
                coverage,
                coverage.coverageAt(TARGET_PRECISION),
                count(outcomes, OutputCheck.VALID_AFTER_RETRY),
                count(outcomes, OutputCheck.INVALID),
                count(outcomes, OutputCheck.CALL_FAILED),
                usage,
                List.copyOf(outcomes));
    }

    /** The share of issues whose first answer was invalid (EVALUATION §3.1, "before the retry"). */
    public double invalidBeforeRetry() {
        return Ratio.of(validAfterRetry + invalid, outcomes.size());
    }

    /** The share of issues whose answer stayed invalid (EVALUATION §3.1, "after the retry"). */
    public double invalidAfterRetry() {
        return Ratio.of(invalid, outcomes.size());
    }

    private static int count(List<EvalOutcome> outcomes, OutputCheck check) {
        return (int)
                outcomes.stream().filter(outcome -> outcome.check() == check).count();
    }
}
