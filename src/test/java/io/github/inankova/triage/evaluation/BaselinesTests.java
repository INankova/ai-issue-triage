package io.github.inankova.triage.evaluation;

import static io.github.inankova.triage.issues.Category.BUG;
import static io.github.inankova.triage.issues.Category.INVALID;
import static io.github.inankova.triage.issues.Category.QUESTION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import io.github.inankova.triage.issues.Category;
import io.github.inankova.triage.issues.GroundTruth;
import java.util.List;
import org.junit.jupiter.api.Test;

/** B0, the majority-class baseline, and picking a baseline by name (EVALUATION §4, ROADMAP P2.6). */
class BaselinesTests {

    private static final List<DatasetRow> TRAIN =
            List.of(row(1, BUG), row(2, INVALID), row(3, INVALID), row(4, QUESTION));

    private static final IssueText ANY_ISSUE = new IssueText("Startup fails", "java.lang.IllegalStateException");

    @Test
    void b0AlwaysPredictsTheMostCommonTrainCategoryWithItsShareAsConfidence() {
        Classifier b0 = MajorityClassifier.trainedOn(TRAIN);

        assertThat(b0.name()).isEqualTo("B0-majority");
        assertThat(b0.classify(ANY_ISSUE)).isEqualTo(new Prediction(INVALID, 0.5)); // 2 of 4 train issues
        assertThat(b0.classify(new IssueText("How do I set the port?", ""))).isEqualTo(new Prediction(INVALID, 0.5));
    }

    @Test
    void b0BreaksATieByTheCategoryOrder() {
        Classifier b0 = MajorityClassifier.trainedOn(List.of(row(1, INVALID), row(2, BUG)));

        assertThat(b0.classify(ANY_ISSUE).category()).isEqualTo(BUG); // BUG is declared before INVALID
    }

    @Test
    void b0NeedsTrainingData() {
        assertThatIllegalArgumentException().isThrownBy(() -> MajorityClassifier.trainedOn(List.of()));
    }

    @Test
    void picksABaselineByNameAndTrainsItOnTheTrainPool() {
        assertThat(Baselines.create("b0", TRAIN).name()).isEqualTo("B0-majority");
        assertThat(Baselines.create("B1", TRAIN).name()).isEqualTo("B1-keywords");
        // B1 falls back to the most common train category when no keyword matches.
        assertThat(Baselines.create("b1", TRAIN)
                        .classify(new IssueText("Odd behaviour", ""))
                        .category())
                .isEqualTo(INVALID);
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Baselines.create("llm", TRAIN))
                .withMessageContaining("b0, b1");
    }

    private static DatasetRow row(int number, Category category) {
        return new DatasetRow(number, new GroundTruth(category, false));
    }
}
