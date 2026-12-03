package io.github.inankova.triage.review.internal;

import static io.github.inankova.triage.issues.Category.BUG;
import static io.github.inankova.triage.issues.Category.DOCUMENTATION;
import static io.github.inankova.triage.issues.Category.QUESTION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import io.github.inankova.triage.review.Decision;
import io.github.inankova.triage.review.ReviewedLabel;
import io.github.inankova.triage.review.Reviews;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Exporting reviewed labels as a new labelled set, never with an issue from a dev or test split (ROADMAP P4.6). */
class ReviewExportCommandTests {

    private static final Instant NOW = Instant.parse("2026-12-03T15:00:00Z");

    private final Reviews reviews = mock(Reviews.class);

    private final ReviewExportCommand command = new ReviewExportCommand(reviews, Clock.fixed(NOW, ZoneOffset.UTC));

    @TempDir
    private Path datasets;

    @TempDir
    private Path output;

    /** Two frozen dataset versions: #200 is in v1's dev split, #300 in v2's test split, #100 only in a train pool. */
    @BeforeEach
    void writeDatasets() throws IOException {
        split("v1", "train.csv", 100);
        split("v1", "dev.csv", 200);
        split("v1", "test.csv", 301);
        split("v2", "dev.csv", 201);
        split("v2", "test.csv", 300);
    }

    @Test
    void writesTheReviewedLabelsAndHoldsOutEveryDevAndTestIssue() throws IOException {
        given(reviews.reviewedLabels())
                .willReturn(List.of(
                        new ReviewedLabel(100, BUG, Decision.ACCEPT, BUG, NOW), // in a train pool: fine to export
                        new ReviewedLabel(200, QUESTION, Decision.CORRECT, BUG, NOW), // v1 dev: held out
                        new ReviewedLabel(300, BUG, Decision.ACCEPT, BUG, NOW), // v2 test: held out
                        new ReviewedLabel(400, DOCUMENTATION, Decision.CORRECT, null, NOW))); // in no dataset yet

        Path folder = command.export(datasets, output);

        assertThat(folder.getFileName()).hasToString("20261203-150000-reviewed-labels");
        // Issue numbers and labels only, never issue text; an empty "predicted" means the model gave no answer.
        assertThat(Files.readString(folder.resolve("reviewed.csv"))).isEqualTo("""
                        number,category,decision,predicted
                        100,BUG,ACCEPT,BUG
                        400,DOCUMENTATION,CORRECT,
                        """);
        assertThat(Files.readString(folder.resolve("README.md")))
                .contains("2 issues (1 accepted, 1 corrected)")
                .contains("2 held out")
                .contains("EVALUATION.md");
    }

    @Test
    void writesAnEmptySetBeforeTheFirstReview() throws IOException {
        given(reviews.reviewedLabels()).willReturn(List.of());

        Path folder = command.export(datasets, output);

        assertThat(Files.readString(folder.resolve("reviewed.csv"))).isEqualTo("number,category,decision,predicted\n");
        assertThat(Files.readString(folder.resolve("README.md"))).contains("0 issues");
    }

    private void split(String version, String file, int number) throws IOException {
        Path folder = Files.createDirectories(datasets.resolve(version));
        Files.writeString(folder.resolve(file), "number,category,regression\n" + number + ",BUG,false\n");
    }
}
