package io.github.inankova.triage.evaluation;

import static io.github.inankova.triage.issues.Category.BUG;
import static io.github.inankova.triage.issues.Category.DOCUMENTATION;
import static io.github.inankova.triage.issues.Category.ENHANCEMENT;
import static io.github.inankova.triage.issues.Category.INVALID;
import static io.github.inankova.triage.issues.Category.QUESTION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import io.github.inankova.triage.issues.Category;
import java.util.ArrayList;
import java.util.List;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;

/**
 * Precision, recall, F1 and macro-F1 checked against numbers worked out by hand (EVALUATION §3.1, ROADMAP P2.5).
 *
 * <p>The example: 10 issues, rows are the expected category and columns the predicted one.
 *
 * <pre>
 *                 predicted BUG  QUESTION  DOCUMENTATION   expected in total
 * BUG                       3       1          0                 4
 * QUESTION                  1       2          0                 3
 * DOCUMENTATION             1       0          2                 3
 * predicted in total        5       3          2                10
 * </pre>
 *
 * <ul>
 *   <li>BUG: precision 3/5 = 0.6, recall 3/4 = 0.75, F1 = 2 · 0.6 · 0.75 / (0.6 + 0.75) = 2/3
 *   <li>QUESTION: precision 2/3, recall 2/3, F1 2/3
 *   <li>DOCUMENTATION: precision 2/2 = 1, recall 2/3, F1 = 2 · 1 · 2/3 / (1 + 2/3) = 0.8
 *   <li>macro-F1 = (2/3 + 2/3 + 0.8) / 3 = 32/45 ≈ 0.711; accuracy = 7/10
 * </ul>
 */
class ClassificationMetricsTests {

    private static final Offset<Double> EXACT = within(1e-9);

    private static final List<EvalOutcome> EXAMPLE = outcomes(
            cell(3, BUG, BUG),
            cell(1, BUG, QUESTION),
            cell(2, QUESTION, QUESTION),
            cell(1, QUESTION, BUG),
            cell(2, DOCUMENTATION, DOCUMENTATION),
            cell(1, DOCUMENTATION, BUG));

    @Test
    void countsExpectedAgainstPredictedInTheConfusionMatrix() {
        ConfusionMatrix matrix = ConfusionMatrix.of(EXAMPLE);

        assertThat(matrix.count(BUG, BUG)).isEqualTo(3);
        assertThat(matrix.count(BUG, QUESTION)).isEqualTo(1);
        assertThat(matrix.count(DOCUMENTATION, BUG)).isEqualTo(1);
        assertThat(matrix.count(DOCUMENTATION, QUESTION)).isZero();
        assertThat(matrix.expected(BUG)).isEqualTo(4);
        assertThat(matrix.predicted(BUG)).isEqualTo(5);
        assertThat(matrix.total()).isEqualTo(10);
    }

    @Test
    void computesPrecisionRecallAndF1PerCategory() {
        ClassificationMetrics metrics = ClassificationMetrics.of(EXAMPLE);

        CategoryMetrics bug = metrics.forCategory(BUG);
        assertThat(bug.precision()).isCloseTo(0.6, EXACT);
        assertThat(bug.recall()).isCloseTo(0.75, EXACT);
        assertThat(bug.f1()).isCloseTo(2.0 / 3, EXACT);

        CategoryMetrics question = metrics.forCategory(QUESTION);
        assertThat(question.precision()).isCloseTo(2.0 / 3, EXACT);
        assertThat(question.recall()).isCloseTo(2.0 / 3, EXACT);
        assertThat(question.f1()).isCloseTo(2.0 / 3, EXACT);

        CategoryMetrics documentation = metrics.forCategory(DOCUMENTATION);
        assertThat(documentation.precision()).isCloseTo(1.0, EXACT);
        assertThat(documentation.recall()).isCloseTo(2.0 / 3, EXACT);
        assertThat(documentation.f1()).isCloseTo(0.8, EXACT);
    }

    @Test
    void averagesF1OverTheCategoriesThatAppear() {
        ClassificationMetrics metrics = ClassificationMetrics.of(EXAMPLE);

        // ENHANCEMENT and INVALID are neither expected nor predicted, so they don't drag the average down.
        assertThat(metrics.macroF1()).isCloseTo(32.0 / 45, EXACT);
        assertThat(metrics.accuracy()).isCloseTo(0.7, EXACT);
        assertThat(metrics.total()).isEqualTo(10);
        assertThat(metrics.correct()).isEqualTo(7);
    }

    @Test
    void scoresACategoryThatIsOnlyEverPredictedAsZero() {
        // Two bugs: one found, one called INVALID. INVALID is predicted but never expected.
        ClassificationMetrics metrics = ClassificationMetrics.of(outcomes(cell(1, BUG, BUG), cell(1, BUG, INVALID)));

        CategoryMetrics invalid = metrics.forCategory(INVALID);
        assertThat(invalid.precision()).isZero(); // 0 of 1 prediction right
        assertThat(invalid.recall()).isZero(); // 0 of 0 expected: no division by zero, just 0
        assertThat(invalid.f1()).isZero();
        assertThat(metrics.forCategory(BUG).f1()).isCloseTo(2.0 / 3, EXACT); // precision 1, recall 1/2
        // A category that is predicted counts in the average: (2/3 + 0) / 2.
        assertThat(metrics.macroF1()).isCloseTo(1.0 / 3, EXACT);
        assertThat(metrics.forCategory(ENHANCEMENT).expected()).isZero();
    }

    @Test
    void countsAnIssueWithoutAnAnswerAsMissedButNotAsAPrediction() {
        // Two bugs: one found, one where the model's output stayed invalid, so there is no answer.
        List<EvalOutcome> outcomes =
                List.of(new EvalOutcome(1, BUG, BUG, 0.9), new EvalOutcome(2, BUG, null, 0.0, OutputCheck.INVALID));

        ClassificationMetrics metrics = ClassificationMetrics.of(outcomes);

        assertThat(metrics.confusion().unanswered(BUG)).isEqualTo(1);
        assertThat(metrics.confusion().total()).isEqualTo(2);
        CategoryMetrics bug = metrics.forCategory(BUG);
        assertThat(bug.expected()).isEqualTo(2); // the missed one still counts as a real bug
        assertThat(bug.predicted()).isEqualTo(1); // but not as a prediction
        assertThat(bug.precision()).isCloseTo(1.0, EXACT);
        assertThat(bug.recall()).isCloseTo(0.5, EXACT);
        assertThat(metrics.accuracy()).isCloseTo(0.5, EXACT);
        assertThat(metrics.macroF1()).isCloseTo(2.0 / 3, EXACT); // only BUG appears
    }

    @Test
    void listsEveryCategoryInDeclaredOrder() {
        assertThat(ClassificationMetrics.of(EXAMPLE).categories())
                .extracting(CategoryMetrics::category)
                .containsExactly(Category.values());
    }

    @Test
    void givesZerosForAnEmptyRun() {
        ClassificationMetrics metrics = ClassificationMetrics.of(List.of());

        assertThat(metrics.total()).isZero();
        assertThat(metrics.accuracy()).isZero();
        assertThat(metrics.macroF1()).isZero();
    }

    /** One cell of the confusion matrix: how many issues were expected as one category and predicted as another. */
    private record Cell(int count, Category expected, Category predicted) {}

    private static Cell cell(int count, Category expected, Category predicted) {
        return new Cell(count, expected, predicted);
    }

    /** Turns cells into outcomes; issue numbers count up from 1 and the confidence doesn't matter here. */
    private static List<EvalOutcome> outcomes(Cell... cells) {
        List<EvalOutcome> outcomes = new ArrayList<>();
        for (Cell cell : cells) {
            for (int i = 0; i < cell.count(); i++) {
                outcomes.add(new EvalOutcome(outcomes.size() + 1, cell.expected(), cell.predicted(), 0.5));
            }
        }
        return outcomes;
    }
}
