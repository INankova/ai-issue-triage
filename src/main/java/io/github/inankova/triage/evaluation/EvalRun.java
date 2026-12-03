package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.llm.LlmUsageSummary;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * The headline numbers of one eval run, a row in {@code eval_run} (ROADMAP P4.4). The full report, with every issue's
 * outcome, stays in {@code report.json}.
 *
 * @param model the model that answered, or {@code null} for a baseline or a report from before P3.7 recorded it
 * @param invalid answers that stayed invalid after the retry
 * @param costUsd what the model calls cost, or {@code null} for a baseline, which calls no model
 */
public record EvalRun(
        String dataset,
        String classifier,
        String model,
        int issues,
        double macroF1,
        double accuracy,
        double coverageAt95,
        int invalid,
        int failedCalls,
        BigDecimal costUsd,
        Instant startedAt) {

    public static EvalRun of(EvalReport report) {
        LlmUsageSummary usage = report.usage();
        return new EvalRun(
                report.dataset(),
                report.classifier(),
                usage == null || usage.models().isEmpty() ? null : usage.models(),
                report.metrics().total(),
                report.metrics().macroF1(),
                report.metrics().accuracy(),
                report.coverageAt95(),
                report.invalid(),
                report.callFailed(),
                usage == null ? null : usage.costUsd(),
                report.startedAt());
    }
}
