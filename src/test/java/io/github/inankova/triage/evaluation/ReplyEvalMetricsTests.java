package io.github.inankova.triage.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import io.github.inankova.triage.evaluation.ReplyCase.Status;
import io.github.inankova.triage.issues.Category;
import io.github.inankova.triage.replies.ReplyKind;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The rubric rates of the reply eval (EVALUATION §3.4, ROADMAP P7.4). */
class ReplyEvalMetricsTests {

    private static final List<ReplyCase> CASES = List.of(
            new ReplyCase(1, Category.BUG, Status.SCORED, ReplyKind.ANSWER, new ReplyScores(true, true, true)),
            new ReplyCase(2, Category.BUG, Status.SCORED, ReplyKind.NEEDS_INFO, new ReplyScores(true, false, true)),
            new ReplyCase(3, Category.QUESTION, Status.INVALID_DRAFT, null, null),
            new ReplyCase(4, Category.INVALID, Status.UNSCORED, ReplyKind.ANSWER, null));

    @Test
    void anInvalidDraftFailsEveryCriterionAndAnUnscoredReplyIsLeftOut() {
        ReplyEvalMetrics metrics = ReplyEvalMetrics.of(CASES);

        assertThat(metrics.replies()).isEqualTo(4);
        assertThat(metrics.measured()).isEqualTo(3); // the two scored replies and the invalid draft
        assertThat(metrics.invalidDrafts()).isEqualTo(1);
        assertThat(metrics.unscored()).isEqualTo(1);
        assertThat(metrics.grounded()).isEqualTo(2);
        assertThat(metrics.correct()).isEqualTo(1);
        assertThat(metrics.appropriate()).isEqualTo(2);
        assertThat(metrics.rate(metrics.grounded())).isCloseTo(2.0 / 3, within(0.001));
    }

    @Test
    void citesIsCheckedInCodeByTheReplyParser() {
        // A valid draft passed the parser: its citations are sources it was shown, and the body and the list agree.
        // The invalid draft didn't, so it fails Cites too.
        assertThat(ReplyEvalMetrics.of(CASES).cites()).isEqualTo(2);
    }

    @Test
    void aReplyPassesOnlyWhenItPassesAllFourCriteria() {
        assertThat(ReplyEvalMetrics.of(CASES).allFour()).isEqualTo(1); // only #1
    }

    @Test
    void countsTheKindsOfValidDrafts() {
        assertThat(ReplyEvalMetrics.of(CASES).kinds())
                .containsExactlyInAnyOrderEntriesOf(Map.of(ReplyKind.ANSWER, 2, ReplyKind.NEEDS_INFO, 1));
    }

    @Test
    void ratesAreZeroWithNothingMeasured() {
        ReplyEvalMetrics metrics = ReplyEvalMetrics.of(List.of(CASES.getLast()));

        assertThat(metrics.measured()).isZero();
        assertThat(metrics.rate(metrics.grounded())).isZero();
    }
}
