package io.github.inankova.triage.evaluation;

import static io.github.inankova.triage.issues.Category.BUG;
import static io.github.inankova.triage.issues.Category.QUESTION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Writing an eval run as {@code report.json} and {@code summary.md} (EVALUATION §7, ROADMAP P2.5).
 *
 * <p>The example: four issues. BUG is predicted three times, two of them right (precision 2/3, recall 1, F1 0.8).
 * QUESTION is predicted once, right (precision 1, recall 1/2, F1 2/3). Macro-F1 = (0.8 + 2/3) / 2 ≈ 0.733. The two most
 * confident predictions are both right, so 50% of the issues can be auto-accepted at 95% precision (threshold 0.8).
 */
class ReportFilesTests {

    private static final EvalReport REPORT = EvalReport.of(
            "classification-v1-dev",
            "fake",
            Instant.parse("2026-11-29T10:00:00Z"),
            List.of(
                    new EvalOutcome(101, BUG, BUG, 0.9),
                    new EvalOutcome(102, BUG, BUG, 0.8),
                    new EvalOutcome(103, QUESTION, BUG, 0.6),
                    new EvalOutcome(104, QUESTION, QUESTION, 0.4)));

    @TempDir
    Path folder;

    @Test
    void writesTheHeadlineNumbersAndTablesAsMarkdown() throws IOException {
        ReportFiles.write(REPORT, folder);

        String summary = Files.readString(folder.resolve("summary.md"));
        assertThat(summary)
                .contains("# Eval: fake on classification-v1-dev")
                .contains("| **Macro-F1** | 0.733 |")
                .contains("| Accuracy | 75.0% (3 of 4) |")
                .contains("| Coverage at 95% precision | 50.0% (threshold 0.800) |")
                .contains("| BUG | 2 | 3 | 2 | 0.667 | 1.000 | 0.800 |")
                .contains("| QUESTION | 2 | 1 | 1 | 1.000 | 0.500 | 0.667 |")
                .contains("| QUESTION | 1 | 0 | 0 | 1 | 0 |") // confusion matrix row: one QUESTION called a BUG
                .contains("| 0.600 | 3 | 75.0% | 0.667 |"); // coverage curve point
    }

    @Test
    void writesEveryNumberAndOutcomeAsJson() throws IOException {
        ReportFiles.write(REPORT, folder);

        JsonNode json = JsonMapper.builder().build().readTree(Files.readString(folder.resolve("report.json")));
        assertThat(json.get("dataset").asString()).isEqualTo("classification-v1-dev");
        assertThat(json.get("startedAt").asString()).isEqualTo("2026-11-29T10:00:00Z");
        assertThat(json.get("metrics").get("macroF1").asDouble()).isCloseTo(11.0 / 15, within(1e-9));
        assertThat(json.get("metrics")
                        .get("confusion")
                        .get("counts")
                        .get("QUESTION")
                        .get("BUG")
                        .asInt())
                .isEqualTo(1);
        assertThat(json.get("coverageAt95").asDouble()).isEqualTo(0.5);
        assertThat(json.get("coverage").get("points")).hasSize(4);
        assertThat(json.get("outcomes")).hasSize(4);
        assertThat(json.get("outcomes").get(2).get("predicted").asString()).isEqualTo("BUG");
    }

    @Test
    void usesADecimalPointWhateverTheComputerLocale() throws IOException {
        Locale original = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("bg-BG")); // Bulgarian formats 0.733 as "0,733"
        try {
            ReportFiles.write(REPORT, folder);
        } finally {
            Locale.setDefault(original);
        }

        assertThat(Files.readString(folder.resolve("summary.md"))).contains("| **Macro-F1** | 0.733 |");
    }

    @Test
    void saysSoWhenNoThresholdReachesTheTargetPrecision() throws IOException {
        EvalReport allWrong = EvalReport.of(
                "classification-v1-dev",
                "fake",
                Instant.parse("2026-11-29T10:00:00Z"),
                List.of(new EvalOutcome(101, BUG, QUESTION, 0.9)));

        ReportFiles.write(allWrong, folder);

        assertThat(Files.readString(folder.resolve("summary.md")))
                .contains("| Coverage at 95% precision | 0.0% (no threshold reaches 95%) |");
    }
}
