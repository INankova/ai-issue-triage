package io.github.inankova.triage.evaluation.internal;

import static io.github.inankova.triage.issues.Category.BUG;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import io.github.inankova.triage.evaluation.EvalOutcome;
import io.github.inankova.triage.evaluation.EvalReport;
import io.github.inankova.triage.evaluation.ReportFiles;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Importing the runs already in {@code eval-output/} (P4.4). */
class EvalImportCommandTests {

    private final EvalRunStore store = mock(EvalRunStore.class);

    private final EvalImportCommand command = new EvalImportCommand(store);

    @TempDir
    private Path output;

    @Test
    void importsEveryReportFolderAndCountsOnlyTheNewRuns() throws IOException {
        write("20261129-114519-B0-majority-classification-v1-dev", "B0-majority");
        write("20261129-114536-B1-keywords-classification-v1-dev", "B1-keywords");
        Files.createDirectories(output.resolve("an-unfinished-run")); // no report.json: skipped
        given(store.save(any())).willReturn(true, false); // the second one was imported before

        assertThat(command.importFrom(output)).isEqualTo(1);
    }

    private void write(String folder, String classifier) throws IOException {
        EvalReport report = EvalReport.of(
                "classification-v1-dev",
                classifier,
                Instant.parse("2026-11-29T11:45:19Z"),
                List.of(new EvalOutcome(1, BUG, BUG, 1.0)));
        ReportFiles.write(report, output.resolve(folder));
    }
}
