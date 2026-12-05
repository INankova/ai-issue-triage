package io.github.inankova.triage.replies;

/**
 * A decision on a reply draft that the rules don't allow (ROADMAP P7.3). The {@link Reason} tells the web layer which
 * status code to answer with.
 */
public class ReplyReviewException extends RuntimeException {

    /** Why the decision was refused. */
    public enum Reason {
        /** The issue has no reply draft with that id. */
        NO_SUCH_DRAFT,
        /** The draft exists, but a newer one replaced it; reviewers decide on the newest. */
        NOT_THE_NEWEST,
        /** Someone already approved or rejected this draft. */
        ALREADY_DECIDED,
        /** The model gave no valid reply, so there is nothing to approve or reject; draft again instead. */
        NOTHING_TO_DECIDE,
        /** The issue was edited after the draft, so the reply may answer text that is gone. */
        ISSUE_CHANGED
    }

    private final Reason reason;

    public ReplyReviewException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
