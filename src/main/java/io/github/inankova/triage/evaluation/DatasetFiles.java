package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.issues.Category;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

/**
 * Writes a dataset version as files: {@code train.csv}, {@code dev.csv}, {@code test.csv} and a {@code README.md}.
 *
 * <p>The CSVs hold issue numbers and expected labels only, never issue text (CLAUDE.md); the text is read from the
 * database when an evaluation runs. Nothing in the files depends on when they were written, so running the command
 * again on the same data gives byte-identical files.
 */
public final class DatasetFiles {

    private static final String HEADER = "number,category,regression\n";

    private DatasetFiles() {}

    /**
     * @param source a short description of the data the split was made from, written to the README
     */
    public static void write(DatasetSplit split, SplitPlan plan, String source, Path folder) throws IOException {
        Files.createDirectories(folder);
        Files.writeString(folder.resolve("train.csv"), csv(split.train()));
        Files.writeString(folder.resolve("dev.csv"), csv(split.dev()));
        Files.writeString(folder.resolve("test.csv"), csv(split.test()));
        Files.writeString(folder.resolve("README.md"), readme(split, plan, source));
    }

    private static String csv(List<LabelledIssue> issues) {
        StringBuilder csv = new StringBuilder(HEADER);
        for (LabelledIssue issue : issues) {
            csv.append(issue.number())
                    .append(',')
                    .append(issue.truth().category())
                    .append(',')
                    .append(issue.truth().regression())
                    .append('\n');
        }
        return csv.toString();
    }

    private static String readme(DatasetSplit split, SplitPlan plan, String source) {
        return """
                # Dataset %1$s

                Frozen evaluation data for AI Issue Triage (EVALUATION §2). Each CSV row is a GitHub issue number of \
                spring-projects/spring-boot with its expected labels; issue text is never stored here. Made by the \
                `datasets` command (ROADMAP P2.3); don't edit these files by hand.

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
                """.formatted(
                        plan.version(),
                        source,
                        plan.seed(),
                        date(plan.devStart()),
                        date(plan.testStart()),
                        quota(plan.devQuota()),
                        quota(plan.testQuota()),
                        countsRow("train", split.train()),
                        countsRow("dev", split.dev()),
                        countsRow("test", split.test()));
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
}
