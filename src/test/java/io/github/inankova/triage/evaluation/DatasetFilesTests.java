package io.github.inankova.triage.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import io.github.inankova.triage.issues.Category;
import io.github.inankova.triage.issues.GroundTruth;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The frozen dataset files hold issue numbers and expected labels only (EVALUATION §2, ROADMAP P2.3, P2.4). */
class DatasetFilesTests {

    @TempDir
    Path folder;

    @Test
    void writesOneCsvPerSplitWithNumbersAndLabelsOnly() throws IOException {
        DatasetSplit split = new DatasetSplit(
                List.of(issue(10, Category.BUG, true), issue(11, Category.ENHANCEMENT, false)),
                List.of(issue(20, Category.QUESTION, false)),
                List.of(issue(30, Category.INVALID, false)));

        DatasetFiles.write(version(split, List.of(), List.of()), folder);

        assertThat(Files.readString(folder.resolve("train.csv"))).isEqualTo("""
                        number,category,regression
                        10,BUG,true
                        11,ENHANCEMENT,false
                        """);
        assertThat(Files.readString(folder.resolve("dev.csv"))).isEqualTo("""
                        number,category,regression
                        20,QUESTION,false
                        """);
        assertThat(Files.readString(folder.resolve("test.csv"))).isEqualTo("""
                        number,category,regression
                        30,INVALID,false
                        """);
    }

    @Test
    void writesAReadmeThatDescribesHowTheFilesWereMade() throws IOException {
        DatasetSplit split = new DatasetSplit(List.of(issue(10, Category.BUG, false)), List.of(), List.of());

        DatasetFiles.write(version(split, List.of(), List.of()), folder);

        assertThat(Files.readString(folder.resolve("README.md")))
                .contains("Dataset v9")
                .contains("Seed: `42`")
                .contains("a test snapshot")
                .contains("| train | 1 | 1 | 0 | 0 | 0 | 0 |");
    }

    @Test
    void writesTheDuplicatePairsAndListsTheSpotCheckSample() throws IOException {
        DuplicatePair ofComment = new DuplicatePair(500, 100, DuplicateRule.DUPLICATE_OF);
        DuplicatePair maintainer = new DuplicatePair(600, 200, DuplicateRule.MAINTAINER_REFERENCE);
        DatasetSplit empty = new DatasetSplit(List.of(), List.of(), List.of());

        DatasetFiles.write(version(empty, List.of(ofComment, maintainer), List.of(maintainer)), folder);

        assertThat(Files.readString(folder.resolve("duplicates.csv"))).isEqualTo("""
                        duplicate,original,rule
                        500,100,DUPLICATE_OF
                        600,200,MAINTAINER_REFERENCE
                        """);
        assertThat(Files.readString(folder.resolve("README.md")))
                .contains("2 pairs")
                .contains(
                        "| [#600](https://github.com/spring-projects/spring-boot/issues/600) "
                                + "| [#200](https://github.com/spring-projects/spring-boot/issues/200) | MAINTAINER_REFERENCE |");
    }

    @Test
    void readsBackTheSplitItWrote() throws IOException {
        DatasetSplit split = new DatasetSplit(
                List.of(issue(10, Category.BUG, true), issue(11, Category.ENHANCEMENT, false)), List.of(), List.of());
        DatasetFiles.write(version(split, List.of(), List.of()), folder);

        assertThat(DatasetFiles.readSplit(folder.resolve("train.csv")))
                .containsExactly(
                        new DatasetRow(10, new GroundTruth(Category.BUG, true)),
                        new DatasetRow(11, new GroundTruth(Category.ENHANCEMENT, false)));
    }

    @Test
    void writesASubsetOfRowsAsASplitFile() throws IOException {
        // The reply set (P7.4) is a frozen subset of dev, stored in the same format.
        List<DatasetRow> rows = List.of(
                new DatasetRow(20, new GroundTruth(Category.QUESTION, false)),
                new DatasetRow(21, new GroundTruth(Category.BUG, true)));
        Path csv = folder.resolve("replies.csv");

        DatasetFiles.writeSplit(rows, csv);

        assertThat(Files.readString(csv)).isEqualTo("""
                        number,category,regression
                        20,QUESTION,false
                        21,BUG,true
                        """);
        assertThat(DatasetFiles.readSplit(csv)).isEqualTo(rows);
    }

    @Test
    void readsBackTheDuplicatePairsItWrote() throws IOException {
        DuplicatePair ofComment = new DuplicatePair(500, 100, DuplicateRule.DUPLICATE_OF);
        DuplicatePair maintainer = new DuplicatePair(600, 200, DuplicateRule.MAINTAINER_REFERENCE);
        DatasetSplit empty = new DatasetSplit(List.of(), List.of(), List.of());
        DatasetFiles.write(version(empty, List.of(ofComment, maintainer), List.of()), folder);

        assertThat(DatasetFiles.readDuplicates(folder.resolve("duplicates.csv")))
                .containsExactly(ofComment, maintainer);
    }

    @Test
    void refusesAFileThatIsNotDuplicatePairs() throws IOException {
        DatasetFiles.write(version(new DatasetSplit(List.of(), List.of(), List.of()), List.of(), List.of()), folder);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> DatasetFiles.readDuplicates(folder.resolve("train.csv")))
                .withMessageContaining("train.csv");
    }

    @Test
    void refusesAFileThatIsNotASplit() throws IOException {
        Path duplicates = folder.resolve("duplicates.csv");
        Files.writeString(duplicates, "duplicate,original,rule\n500,100,DUPLICATE_OF\n");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> DatasetFiles.readSplit(duplicates))
                .withMessageContaining("duplicates.csv");
    }

    private static DatasetVersion version(
            DatasetSplit split, List<DuplicatePair> duplicates, List<DuplicatePair> spotCheck) {
        return new DatasetVersion(plan(), "a test snapshot", split, duplicates, spotCheck);
    }

    private static SplitPlan plan() {
        return new SplitPlan(
                "v9",
                42,
                Instant.parse("2024-01-01T00:00:00Z"),
                Instant.parse("2025-01-01T00:00:00Z"),
                Map.of(Category.BUG, 1),
                Map.of(Category.BUG, 1));
    }

    private static LabelledIssue issue(int number, Category category, boolean regression) {
        return new LabelledIssue(number, Instant.parse("2023-01-01T00:00:00Z"), new GroundTruth(category, regression));
    }
}
