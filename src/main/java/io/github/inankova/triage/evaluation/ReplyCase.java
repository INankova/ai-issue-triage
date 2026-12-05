package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.issues.Category;
import io.github.inankova.triage.replies.ReplyKind;

/**
 * One issue of the reply eval and how its reply scored (ROADMAP P7.4).
 *
 * @param category the issue's real category, from the dataset
 * @param kind the kind of the valid draft, or {@code null} when there is none
 * @param scores the judge's scores, or {@code null} unless the status is {@link Status#SCORED}
 */
public record ReplyCase(int number, Category category, Status status, ReplyKind kind, ReplyScores scores) {

    public enum Status {
        /** The draft was valid and the judge scored it. */
        SCORED,
        /**
         * The drafting model's answer stayed invalid after the retry, so there is no reply. It fails every criterion,
         * and the judge isn't asked.
         */
        INVALID_DRAFT,
        /** A model call failed, or the judge's own answer stayed invalid: the reply is left out of the rates. */
        UNSCORED
    }
}
