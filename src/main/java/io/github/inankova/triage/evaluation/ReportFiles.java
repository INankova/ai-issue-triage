package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.issues.Category;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.StringJoiner;
import tools.jackson.databind.json.JsonMapper;

/**
 * Writes an eval run as {@code report.json}, with every number and outcome for tools, and {@code summary.md}, with the
 * headline numbers and tables for people (EVALUATION §7).
 *
 * <p>Numbers are formatted with {@link Locale#ROOT}, so a decimal is written with a point even on a computer set to a
 * language that uses a comma, such as Bulgarian.
 */
public final class ReportFiles {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private ReportFiles() {}

    public static void write(EvalReport report, Path folder) throws IOException {
        Files.createDirectories(folder);
        Files.writeString(
                folder.resolve("report.json"),
                JSON.writerWithDefaultPrettyPrinter().writeValueAsString(report));
        Files.writeString(folder.resolve("summary.md"), summary(report));
    }

    private static String summary(EvalReport report) {
        ClassificationMetrics metrics = report.metrics();
        return String.format(
                Locale.ROOT,
                """
                # Eval: %s on %s

                Started %s · %d issues

                | Metric | Value |
                |---|---:|
                %s

                ## Per category

                | Category | Expected | Predicted | Correct | Precision | Recall | F1 |
                |---|---:|---:|---:|---:|---:|---:|
                %s

                ## Confusion matrix

                Rows are the expected category, columns the predicted one.

                %s

                ## Coverage curve

                Each row accepts every prediction whose confidence is at or above the threshold.

                | Threshold | Accepted | Coverage | Precision |
                |---:|---:|---:|---:|
                %s
                %s""",
                report.classifier(),
                report.dataset(),
                report.startedAt(),
                metrics.total(),
                metricRows(report),
                categoryRows(metrics),
                confusionTable(metrics.confusion()),
                coverageRows(report.coverage()),
                usageSection(report));
    }

    /** The headline numbers; a run that called a model also shows how usable its outputs were. */
    private static String metricRows(EvalReport report) {
        ClassificationMetrics metrics = report.metrics();
        StringJoiner rows = new StringJoiner("\n");
        rows.add("| **Macro-F1** | " + decimal(metrics.macroF1()) + " |");
        rows.add(String.format(
                Locale.ROOT,
                "| Accuracy | %s (%d of %d) |",
                percent(metrics.accuracy()),
                metrics.correct(),
                metrics.total()));
        rows.add("| Coverage at 95% precision | " + coverageAtTarget(report) + " |");
        boolean anyUnusable = report.validAfterRetry() + report.invalid() + report.callFailed() > 0;
        if (report.usage() != null || anyUnusable) {
            rows.add("| Invalid output before / after the retry | " + percent(report.invalidBeforeRetry()) + " / "
                    + percent(report.invalidAfterRetry()) + " |");
            rows.add("| Failed model calls | " + report.callFailed() + " of " + metrics.total() + " |");
        }
        return rows.toString();
    }

    /** What the model calls used, measured from {@code llm_call}; empty for a classifier that calls no model. */
    private static String usageSection(EvalReport report) {
        if (report.usage() == null) {
            return "";
        }
        return String.format(
                Locale.ROOT,
                """

                ## Model calls

                Measured from `llm_call`, retries included.

                | Measure | Value |
                |---|---:|
                | Model | %s |
                | Calls | %d (%d failed) |
                | Tokens in / out | %,d / %,d |
                | Latency per call p50 / p95 | %.1f s / %.1f s |
                | Cost | $%.4f |
                """,
                report.usage().models(),
                report.usage().calls(),
                report.usage().failed(),
                report.usage().inputTokens(),
                report.usage().outputTokens(),
                report.usage().p50LatencyMs() / 1000,
                report.usage().p95LatencyMs() / 1000,
                report.usage().costUsd());
    }

    /** For example "50.0% (threshold 0.800)". */
    private static String coverageAtTarget(EvalReport report) {
        return report.coverage()
                .bestAt(EvalReport.TARGET_PRECISION)
                .map(point -> percent(point.coverage()) + " (threshold " + decimal(point.threshold()) + ")")
                .orElse(percent(0) + " (no threshold reaches 95%)");
    }

    private static String categoryRows(ClassificationMetrics metrics) {
        StringJoiner rows = new StringJoiner("\n");
        for (CategoryMetrics category : metrics.categories()) {
            rows.add(String.format(
                    Locale.ROOT,
                    "| %s | %d | %d | %d | %s | %s | %s |",
                    category.category(),
                    category.expected(),
                    category.predicted(),
                    category.correct(),
                    decimal(category.precision()),
                    decimal(category.recall()),
                    decimal(category.f1())));
        }
        return rows.toString();
    }

    private static String confusionTable(ConfusionMatrix matrix) {
        StringJoiner header = new StringJoiner(" | ", "| Expected \\ Predicted | ", " |");
        StringJoiner separator = new StringJoiner("|", "|---|", "|");
        for (Category predicted : Category.values()) {
            header.add(predicted.name());
            separator.add("---:");
        }
        header.add("No answer"); // invalid output or a failed call
        separator.add("---:");
        StringJoiner table = new StringJoiner("\n");
        table.add(header.toString()).add(separator.toString());
        for (Category expected : Category.values()) {
            StringJoiner row = new StringJoiner(" | ", "| ", " |");
            row.add(expected.name());
            for (Category predicted : Category.values()) {
                row.add(String.valueOf(matrix.count(expected, predicted)));
            }
            row.add(String.valueOf(matrix.unanswered(expected)));
            table.add(row.toString());
        }
        return table.toString();
    }

    private static String coverageRows(CoverageCurve curve) {
        StringJoiner rows = new StringJoiner("\n");
        for (CoveragePoint point : curve.points()) {
            rows.add(String.format(
                    Locale.ROOT,
                    "| %s | %d | %s | %s |",
                    decimal(point.threshold()),
                    point.accepted(),
                    percent(point.coverage()),
                    decimal(point.precision())));
        }
        return rows.toString();
    }

    /** Three decimals, for example 0.733. */
    private static String decimal(double value) {
        return String.format(Locale.ROOT, "%.3f", value);
    }

    /** A share as a percentage with one decimal, for example 75.0%. */
    private static String percent(double share) {
        return String.format(Locale.ROOT, "%.1f%%", share * 100);
    }
}
