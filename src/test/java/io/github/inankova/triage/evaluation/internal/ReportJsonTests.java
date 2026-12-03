package io.github.inankova.triage.evaluation.internal;

import static io.github.inankova.triage.issues.Category.BUG;
import static io.github.inankova.triage.issues.Category.QUESTION;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.inankova.triage.evaluation.EvalOutcome;
import io.github.inankova.triage.evaluation.EvalReport;
import io.github.inankova.triage.evaluation.EvalRun;
import io.github.inankova.triage.evaluation.OutputCheck;
import io.github.inankova.triage.evaluation.ReportFiles;
import io.github.inankova.triage.llm.LlmUsageSummary;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Reading the headline numbers back from a {@code report.json}, to import earlier runs into {@code eval_run} (P4.4). */
class ReportJsonTests {

    private static final Instant STARTED = Instant.parse("2026-11-30T12:24:02Z");

    private static final List<EvalOutcome> OUTCOMES = List.of(
            new EvalOutcome(1, BUG, BUG, 0.9),
            new EvalOutcome(2, QUESTION, BUG, 0.8),
            new EvalOutcome(3, QUESTION, null, 0, OutputCheck.INVALID));

    @TempDir
    private Path folder;

    @Test
    void readsBackWhatAModelRunWrote() throws IOException {
        LlmUsageSummary usage = new LlmUsageSummary("llama3.2", 4, 1, 400, 40, new BigDecimal("0.0125"), 1000, 2000);
        EvalReport report = EvalReport.of("classification-v1-test", "LLM-v1", STARTED, OUTCOMES, usage);
        ReportFiles.write(report, folder);

        EvalRun run = ReportJson.read(folder.resolve("report.json"));

        assertThat(run).isEqualTo(EvalRun.of(report));
        assertThat(run.model()).isEqualTo("llama3.2");
        assertThat(run.invalid()).isEqualTo(1);
    }

    @Test
    void readsBackWhatABaselineWrote() throws IOException {
        EvalReport report = EvalReport.of("classification-v1-test", "B1-keywords", STARTED, OUTCOMES);
        ReportFiles.write(report, folder);

        EvalRun run = ReportJson.read(folder.resolve("report.json"));

        assertThat(run).isEqualTo(EvalRun.of(report));
        assertThat(run.model()).isNull();
        assertThat(run.costUsd()).isNull();
    }

    @Test
    void readsAReportFromBeforeTheOutputChecksAndTheModelWereRecorded() {
        // Reports from P2.6 have no invalid, callFailed or usage; P3.6 added usage, P3.7 its models.
        String older = """
                {
                  "dataset" : "classification-v1-dev",
                  "classifier" : "LLM-v1",
                  "startedAt" : "2026-11-30T11:23:47Z",
                  "metrics" : { "total" : 200, "correct" : 110, "accuracy" : 0.55, "macroF1" : 0.519 },
                  "coverageAt95" : 0.0,
                  "usage" : { "calls" : 200, "failed" : 0, "costUsd" : 0 },
                  "outcomes" : [ ]
                }
                """;

        EvalRun run = ReportJson.parse(older);

        assertThat(run)
                .isEqualTo(new EvalRun(
                        "classification-v1-dev",
                        "LLM-v1",
                        null,
                        200,
                        0.519,
                        0.55,
                        0.0,
                        0,
                        0,
                        new BigDecimal("0"),
                        Instant.parse("2026-11-30T11:23:47Z")));
    }
}
