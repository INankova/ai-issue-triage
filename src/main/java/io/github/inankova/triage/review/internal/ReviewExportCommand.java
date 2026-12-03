package io.github.inankova.triage.review.internal;

import io.github.inankova.triage.evaluation.DatasetFiles;
import io.github.inankova.triage.evaluation.DatasetRow;
import io.github.inankova.triage.review.Decision;
import io.github.inankova.triage.review.ReviewedLabel;
import io.github.inankova.triage.review.Reviews;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Exports the reviewed labels as a new labelled set (ROADMAP P4.6, EVALUATION §2.6): issue numbers and categories
 * only, never issue text. An issue in the dev or test split of any frozen dataset version is held out, because
 * training on it would leak into the numbers those splits measure.
 *
 * <pre>
 * .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=review-export"
 * </pre>
 */
@Component
@Profile("review-export")
class ReviewExportCommand implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ReviewExportCommand.class);

    /** Relative to the working directory, which is the project root when run through Maven. */
    private static final Path DATASETS = Path.of("src", "test", "resources", "eval");

    private static final Path OUTPUT = Path.of("eval-output");

    private static final DateTimeFormatter FOLDER_TIME =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

    private static final DateTimeFormatter README_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'").withZone(ZoneOffset.UTC);

    private final Reviews reviews;

    private final Clock clock;

    ReviewExportCommand(Reviews reviews, Clock clock) {
        this.reviews = reviews;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        Path folder = export(DATASETS, OUTPUT);
        log.info("Reviewed labels written to {}", folder.toAbsolutePath());
    }

    /** Writes {@code reviewed.csv} and {@code README.md} to a new folder under {@code output}, and returns it. */
    Path export(Path datasets, Path output) throws IOException {
        Set<Integer> heldOut = devAndTestNumbers(datasets);
        List<ReviewedLabel> reviewed = reviews.reviewedLabels();
        List<ReviewedLabel> exported = reviewed.stream()
                .filter(label -> !heldOut.contains(label.number()))
                .toList();

        Instant now = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        Path folder = Files.createDirectories(output.resolve(FOLDER_TIME.format(now) + "-reviewed-labels"));
        Files.writeString(folder.resolve("reviewed.csv"), csv(exported));
        Files.writeString(folder.resolve("README.md"), readme(exported, reviewed.size() - exported.size(), now));
        return folder;
    }

    /** Every issue number in a {@code dev.csv} or {@code test.csv} of any dataset version, such as {@code v1/}. */
    private static Set<Integer> devAndTestNumbers(Path datasets) throws IOException {
        Set<Integer> numbers = new HashSet<>();
        try (Stream<Path> versions = Files.list(datasets)) {
            for (Path version : versions.filter(Files::isDirectory).toList()) {
                for (String split : List.of("dev.csv", "test.csv")) {
                    Path file = version.resolve(split);
                    if (Files.isRegularFile(file)) {
                        DatasetFiles.readSplit(file).stream()
                                .map(DatasetRow::number)
                                .forEach(numbers::add);
                    }
                }
            }
        }
        return numbers;
    }

    /** One row per issue: its number, the reviewed category, the decision and the model's category (empty if none). */
    private static String csv(List<ReviewedLabel> labels) {
        StringBuilder csv = new StringBuilder("number,category,decision,predicted\n");
        for (ReviewedLabel label : labels) {
            csv.append(label.number())
                    .append(',')
                    .append(label.category())
                    .append(',')
                    .append(label.decision())
                    .append(',')
                    .append(label.predicted() == null ? "" : label.predicted())
                    .append('\n');
        }
        return csv.toString();
    }

    private static String readme(List<ReviewedLabel> exported, int heldOut, Instant exportedAt) {
        long accepted = exported.stream()
                .filter(label -> label.decision() == Decision.ACCEPT)
                .count();
        return """
                # Reviewed labels, exported %s

                One row per reviewed issue in `reviewed.csv`: the issue number, the reviewer's category (the model's \
                when the decision accepted it), the decision, and the model's category. Issue numbers and labels \
                only, never issue text.

                - Exported: %d issues (%d accepted, %d corrected)
                - %d held out, because they are in the dev or test split of a frozen dataset version

                How these labels may extend a train pool, and why never a dev or test split: docs/EVALUATION.md §2.6.
                """.formatted(
                        README_TIME.format(exportedAt), exported.size(), accepted, exported.size() - accepted, heldOut);
    }
}
