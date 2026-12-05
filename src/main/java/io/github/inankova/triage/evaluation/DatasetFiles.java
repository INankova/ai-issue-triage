package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.issues.Category;
import io.github.inankova.triage.issues.GroundTruth;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

/**
 * Writes a dataset version as files: {@code train.csv}, {@code dev.csv}, {@code test.csv}, {@code duplicates.csv} and
 * a {@code README.md}, and reads the split files back for an eval run.
 *
 * <p>The CSVs hold issue numbers and expected labels only, never issue text (CLAUDE.md); the text is read from the
 * database when an evaluation runs. Nothing in the files depends on when they were written, so running the command
 * again on the same data gives byte-identical files.
 */
public final class DatasetFiles {

    private static final String SPLIT_HEADER = "number,category,regression\n";

    private static final String DUPLICATES_HEADER = "duplicate,original,rule\n";

    private static final String ISSUE_URL = "https://github.com/spring-projects/spring-boot/issues/";

    private DatasetFiles() {}

    public static void write(DatasetVersion version, Path folder) throws IOException {
        Files.createDirectories(folder);
        Files.writeString(folder.resolve("train.csv"), splitCsv(version.split().train()));
        Files.writeString(folder.resolve("dev.csv"), splitCsv(version.split().dev()));
        Files.writeString(folder.resolve("test.csv"), splitCsv(version.split().test()));
        Files.writeString(folder.resolve("duplicates.csv"), duplicatesCsv(version.duplicates()));
        Files.writeString(folder.resolve("README.md"), readme(version));
    }

    /** Writes rows in the format of a split file, such as the frozen reply set (P7.4); {@link #readSplit} reads it. */
    public static void writeSplit(List<DatasetRow> rows, Path csv) throws IOException {
        Files.writeString(csv, rowsCsv(rows));
    }

    /** Reads a split file written by {@link #write}, such as {@code dev.csv}: one row per issue, in file order. */
    public static List<DatasetRow> readSplit(Path csv) throws IOException {
        List<String> lines = Files.readAllLines(csv);
        String header = SPLIT_HEADER.strip();
        if (lines.isEmpty() || !lines.getFirst().equals(header)) {
            throw new IllegalArgumentException(csv + " is not a dataset split: its first line should be " + header);
        }
        List<DatasetRow> rows = new ArrayList<>();
        for (String line : lines.subList(1, lines.size())) {
            String[] fields = line.split(",");
            rows.add(new DatasetRow(
                    Integer.parseInt(fields[0]),
                    new GroundTruth(Category.valueOf(fields[1]), Boolean.parseBoolean(fields[2]))));
        }
        return rows;
    }

    /** Reads the duplicate pairs written by {@link #write}, {@code duplicates.csv}, in file order (P5.4). */
    public static List<DuplicatePair> readDuplicates(Path csv) throws IOException {
        List<String> lines = Files.readAllLines(csv);
        String header = DUPLICATES_HEADER.strip();
        if (lines.isEmpty() || !lines.getFirst().equals(header)) {
            throw new IllegalArgumentException(
                    csv + " is not a list of duplicate pairs: its first line should be " + header);
        }
        List<DuplicatePair> pairs = new ArrayList<>();
        for (String line : lines.subList(1, lines.size())) {
            String[] fields = line.split(",");
            pairs.add(new DuplicatePair(
                    Integer.parseInt(fields[0]), Integer.parseInt(fields[1]), DuplicateRule.valueOf(fields[2])));
        }
        return pairs;
    }

    private static String splitCsv(List<LabelledIssue> issues) {
        return rowsCsv(issues.stream()
                .map(issue -> new DatasetRow(issue.number(), issue.truth()))
                .toList());
    }

    private static String rowsCsv(List<DatasetRow> rows) {
        StringBuilder csv = new StringBuilder(SPLIT_HEADER);
        for (DatasetRow row : rows) {
            csv.append(row.number())
                    .append(',')
                    .append(row.truth().category())
                    .append(',')
                    .append(row.truth().regression())
                    .append('\n');
        }
        return csv.toString();
    }

    private static String duplicatesCsv(List<DuplicatePair> pairs) {
        StringBuilder csv = new StringBuilder(DUPLICATES_HEADER);
        for (DuplicatePair pair : pairs) {
            csv.append(pair.duplicate())
                    .append(',')
                    .append(pair.original())
                    .append(',')
                    .append(pair.rule())
                    .append('\n');
        }
        return csv.toString();
    }

    private static String readme(DatasetVersion version) {
        SplitPlan plan = version.plan();
        DatasetSplit split = version.split();
        return """
                # Dataset %1$s

                Frozen evaluation data for AI Issue Triage (EVALUATION §2). Each CSV row holds GitHub issue numbers of \
                spring-projects/spring-boot with their expected labels; issue text is never stored here. Made by the \
                `datasets` command (ROADMAP P2.3, P2.4); don't edit these files by hand.

                - Source: %2$s
                - Seed: `%3$d`
                - Train: every usable issue created before %4$s
                - Dev: issues created from %4$s to before %5$s, sampled per category: %6$s
                - Test: issues created from %5$s on, sampled per category: %7$s

                | Split | Issues | BUG | ENHANCEMENT | DOCUMENTATION | QUESTION | INVALID |
                |---|---:|---:|---:|---:|---:|---:|
                %8$s
                %9$s
                %10$s

                ## Duplicate pairs

                `duplicates.csv` holds %11$d pairs of a duplicate and its original (EVALUATION §2.3). Both are stored \
                issues that pass the noise filter, and the original is older. %12$d were found by a "duplicate of #N" \
                comment or an issue link (`DUPLICATE_OF`), %13$d by a maintainer's "#N" reference \
                (`MAINTAINER_REFERENCE`).

                ### Spot-check sample

                These %14$d pairs, picked with the same seed, are checked by hand (ROADMAP P2.4). The result is \
                recorded in EVALUATION §2.3.

                | Duplicate | Original | Rule |
                |---|---|---|
                %15$s
                """.formatted(
                        plan.version(),
                        version.source(),
                        plan.seed(),
                        date(plan.devStart()),
                        date(plan.testStart()),
                        quota(plan.devQuota()),
                        quota(plan.testQuota()),
                        countsRow("train", split.train()),
                        countsRow("dev", split.dev()),
                        countsRow("test", split.test()),
                        version.duplicates().size(),
                        countByRule(version.duplicates(), DuplicateRule.DUPLICATE_OF),
                        countByRule(version.duplicates(), DuplicateRule.MAINTAINER_REFERENCE),
                        version.spotCheck().size(),
                        spotCheckRows(version.spotCheck()));
    }

    private static String date(Instant instant) {
        return instant.atZone(ZoneOffset.UTC).toLocalDate().toString();
    }

    /** For example "BUG 80, ENHANCEMENT 70", in the categories' declared order. */
    private static String quota(Map<Category, Integer> quota) {
        StringJoiner text = new StringJoiner(", ");
        for (Category category : Category.values()) {
            if (quota.containsKey(category)) {
                text.add(category + " " + quota.get(category));
            }
        }
        return text.toString();
    }

    private static String countsRow(String name, List<LabelledIssue> issues) {
        StringJoiner row = new StringJoiner(" | ", "| ", " |");
        row.add(name).add(String.valueOf(issues.size()));
        for (Category category : Category.values()) {
            row.add(String.valueOf(issues.stream()
                    .filter(issue -> issue.truth().category() == category)
                    .count()));
        }
        return row.toString();
    }

    private static long countByRule(List<DuplicatePair> pairs, DuplicateRule rule) {
        return pairs.stream().filter(pair -> pair.rule() == rule).count();
    }

    private static String spotCheckRows(List<DuplicatePair> pairs) {
        StringJoiner rows = new StringJoiner("\n");
        for (DuplicatePair pair : pairs) {
            rows.add("| %s | %s | %s |".formatted(link(pair.duplicate()), link(pair.original()), pair.rule()));
        }
        return rows.toString();
    }

    private static String link(int number) {
        return "[#" + number + "](" + ISSUE_URL + number + ")";
    }
}
