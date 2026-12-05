package io.github.inankova.triage.replies.internal;

import io.github.inankova.triage.replies.ReplyDraft.Status;
import io.github.inankova.triage.replies.ReplyReviewException;
import io.github.inankova.triage.replies.ReplyReviewException.Reason;
import io.github.inankova.triage.replies.ReplyReviews;
import io.github.inankova.triage.replies.StoredReply;
import java.time.Clock;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * The rules of a reply review (ROADMAP P7.3): a reviewer decides on the newest draft of an issue, the one the page
 * shows, and decides once. A reply to text that changed since can be rejected but not approved. Approving only stores
 * the decision; nothing is posted to GitHub.
 */
@Service
class ReplyReviewService implements ReplyReviews {

    private final ReplyDraftStore store;

    private final Clock clock;

    ReplyReviewService(ReplyDraftStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    @Override
    public Optional<StoredReply> newest(String repo, int number) {
        return store.newest(repo, number);
    }

    @Override
    public StoredReply approve(String repo, int number, long draftId) {
        StoredReply reply = undecidedNewest(repo, number, draftId);
        if (reply.issueChanged()) {
            throw new ReplyReviewException(
                    Reason.ISSUE_CHANGED, "#" + number + " was edited after this draft; draft again or reject it");
        }
        return decide(repo, number, draftId, Status.APPROVED);
    }

    @Override
    public StoredReply reject(String repo, int number, long draftId) {
        undecidedNewest(repo, number, draftId);
        return decide(repo, number, draftId, Status.REJECTED);
    }

    /** The issue's newest draft, if that is the one with {@code draftId} and it still waits for a decision. */
    private StoredReply undecidedNewest(String repo, int number, long draftId) {
        StoredReply newest = store.newest(repo, number)
                .orElseThrow(
                        () -> new ReplyReviewException(Reason.NO_SUCH_DRAFT, "#" + number + " has no reply draft"));
        if (newest.id() != draftId) {
            if (store.find(repo, number, draftId).isPresent()) {
                throw new ReplyReviewException(
                        Reason.NOT_THE_NEWEST, "#" + number + " has a newer draft; reload the page to see it");
            }
            throw new ReplyReviewException(Reason.NO_SUCH_DRAFT, "#" + number + " has no reply draft " + draftId);
        }
        return switch (newest.draft().status()) {
            case DRAFT -> newest;
            case INVALID_OUTPUT ->
                throw new ReplyReviewException(
                        Reason.NOTHING_TO_DECIDE, "The model gave no valid reply for #" + number + "; draft again");
            case APPROVED, REJECTED ->
                throw new ReplyReviewException(
                        Reason.ALREADY_DECIDED, "Someone already decided on this reply draft for #" + number);
        };
    }

    private StoredReply decide(String repo, int number, long draftId, Status status) {
        if (!store.decide(draftId, status, clock.instant())) {
            // Between the check and the update, someone else decided first.
            throw new ReplyReviewException(
                    Reason.ALREADY_DECIDED, "Someone already decided on this reply draft for #" + number);
        }
        return store.find(repo, number, draftId).orElseThrow();
    }
}
