package io.github.inankova.triage.review;

/**
 * A review action that the rules don't allow. The {@link Reason} tells the web layer which status code to answer with.
 */
public class ReviewException extends RuntimeException {

    /** Why the action was refused. */
    public enum Reason {
        /** The issue has no classification with that id. */
        NO_SUCH_RESULT,
        /** The classification exists, but a newer one replaced it; reviewers decide on the newest. */
        NOT_THE_NEWEST,
        /** Someone already decided on this classification. */
        ALREADY_DECIDED,
        /** The model gave no valid answer, so there is nothing to accept; it can only be corrected. */
        NO_ANSWER_TO_ACCEPT,
        /** A correction to the category the model already gave, which is an acceptance. */
        SAME_CATEGORY
    }

    private final Reason reason;

    public ReviewException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
