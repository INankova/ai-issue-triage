package io.github.inankova.triage.replies;

import java.util.Optional;

/**
 * A reviewer reads the newest reply draft of an issue and approves or rejects it (DESIGN §10, ROADMAP P7.3). Approving
 * only stores the decision: nothing is posted to GitHub.
 */
public interface ReplyReviews {

    /** The issue's newest reply draft, or empty while none was made. */
    Optional<StoredReply> newest(String repo, int number);

    /**
     * Approves the draft.
     *
     * @throws ReplyReviewException if the rules refuse it, for example because the issue was edited after the draft
     */
    StoredReply approve(String repo, int number, long draftId);

    /**
     * Rejects the draft.
     *
     * @throws ReplyReviewException if the rules refuse it, for example because the draft isn't the newest
     */
    StoredReply reject(String repo, int number, long draftId);
}
