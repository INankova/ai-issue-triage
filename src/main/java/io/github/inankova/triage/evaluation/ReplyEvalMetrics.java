package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.replies.ReplyKind;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The rubric rates of the reply eval (EVALUATION §3.4, ROADMAP P7.4). Each count is of {@link #measured} replies: the
 * scored ones, plus invalid drafts, which fail every criterion. Unscored replies (a failed call, or a judge answer that
 * stayed invalid) are not counted.
 *
 * @param cites valid drafts: the reply parser already checked that each citation is a source the model was shown, that
 *     the body and the citations agree, and that an answer cites at least one source
 * @param allFour replies that pass all four criteria
 * @param kinds the kinds of the valid drafts, scored or not
 */
public record ReplyEvalMetrics(
        int replies,
        int measured,
        int invalidDrafts,
        int unscored,
        int grounded,
        int cites,
        int correct,
        int appropriate,
        int allFour,
        Map<ReplyKind, Integer> kinds) {

    public static ReplyEvalMetrics of(List<ReplyCase> cases) {
        int invalidDrafts = 0;
        int unscored = 0;
        int grounded = 0;
        int cites = 0;
        int correct = 0;
        int appropriate = 0;
        int allFour = 0;
        Map<ReplyKind, Integer> kinds = new EnumMap<>(ReplyKind.class);
        for (ReplyCase reply : cases) {
            if (reply.kind() != null) {
                kinds.merge(reply.kind(), 1, Integer::sum);
            }
            switch (reply.status()) {
                case INVALID_DRAFT -> invalidDrafts++;
                case UNSCORED -> unscored++;
                case SCORED -> {
                    ReplyScores scores = reply.scores();
                    cites++;
                    grounded += scores.grounded() ? 1 : 0;
                    correct += scores.correct() ? 1 : 0;
                    appropriate += scores.appropriate() ? 1 : 0;
                    allFour += scores.grounded() && scores.correct() && scores.appropriate() ? 1 : 0;
                }
            }
        }
        int measured = cases.size() - unscored;
        return new ReplyEvalMetrics(
                cases.size(),
                measured,
                invalidDrafts,
                unscored,
                grounded,
                cites,
                correct,
                appropriate,
                allFour,
                Collections.unmodifiableMap(kinds)); // in the order of ReplyKind
    }

    /** {@code count} as a share of the measured replies, such as {@code rate(grounded())}; 0 with none measured. */
    public double rate(int count) {
        return Ratio.of(count, measured);
    }
}
