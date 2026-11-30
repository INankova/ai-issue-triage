package io.github.inankova.triage.evaluation;

import static io.github.inankova.triage.issues.Category.BUG;
import static io.github.inankova.triage.issues.Category.QUESTION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Running a classifier over a dataset (ROADMAP P2.5). */
class EvalRunnerTests {

    /** Calls anything with a question mark in the title a QUESTION, everything else a BUG, and remembers its input. */
    private static final class FakeClassifier implements Classifier {

        private final List<IssueText> seen = new ArrayList<>();

        @Override
        public String name() {
            return "fake";
        }

        @Override
        public Prediction classify(IssueText issue) {
            seen.add(issue);
            return issue.title().contains("?") ? new Prediction(QUESTION, 0.6) : new Prediction(BUG, 0.9);
        }
    }

    @Test
    void classifiesEveryCaseInOrderAndKeepsTheExpectedCategory() {
        FakeClassifier classifier = new FakeClassifier();
        List<EvalCase> cases = List.of(
                new EvalCase(101, BUG, new IssueText("Startup fails", "Stack trace below")),
                new EvalCase(102, QUESTION, new IssueText("How do I set the port?", "")),
                new EvalCase(103, QUESTION, new IssueText("Port setting", "How do I change it")));

        List<EvalOutcome> outcomes = EvalRunner.run(classifier, cases);

        assertThat(outcomes)
                .containsExactly(
                        new EvalOutcome(101, BUG, BUG, 0.9),
                        new EvalOutcome(102, QUESTION, QUESTION, 0.6),
                        new EvalOutcome(103, QUESTION, BUG, 0.9));
        assertThat(outcomes).extracting(EvalOutcome::correct).containsExactly(true, true, false);
        assertThat(classifier.seen)
                .extracting(IssueText::title)
                .containsExactly("Startup fails", "How do I set the port?", "Port setting");
    }

    @Test
    void rejectsAConfidenceOutsideZeroToOne() {
        assertThatIllegalArgumentException().isThrownBy(() -> new Prediction(BUG, 1.2));
        assertThatIllegalArgumentException().isThrownBy(() -> new Prediction(BUG, -0.1));
        assertThatIllegalArgumentException().isThrownBy(() -> new Prediction(BUG, Double.NaN));
        assertThat(new Prediction(BUG, 1.0).confidence()).isEqualTo(1.0);
    }

    @Test
    void recordsAnIssueWithoutAnAnswerAndWhy() {
        Classifier failing = new Classifier() {
            @Override
            public String name() {
                return "failing";
            }

            @Override
            public Prediction classify(IssueText issue) {
                return Prediction.noAnswer(OutputCheck.INVALID);
            }
        };

        List<EvalOutcome> outcomes =
                EvalRunner.run(failing, List.of(new EvalCase(101, BUG, new IssueText("Startup fails", ""))));

        assertThat(outcomes).containsExactly(new EvalOutcome(101, BUG, null, 0.0, OutputCheck.INVALID));
        assertThat(outcomes.getFirst().correct()).isFalse();
    }

    @Test
    void allowsNoCategoryOnlyForAMissingAnswer() {
        assertThat(new Prediction(BUG, 0.7, OutputCheck.VALID_AFTER_RETRY).check())
                .isEqualTo(OutputCheck.VALID_AFTER_RETRY);
        assertThat(Prediction.noAnswer(OutputCheck.CALL_FAILED).category()).isNull();
        assertThatIllegalArgumentException().isThrownBy(() -> Prediction.noAnswer(OutputCheck.VALID));
        assertThatIllegalArgumentException().isThrownBy(() -> new Prediction(null, 0.5, OutputCheck.VALID));
        assertThatIllegalArgumentException().isThrownBy(() -> new Prediction(BUG, 0.5, OutputCheck.INVALID));
    }
}
