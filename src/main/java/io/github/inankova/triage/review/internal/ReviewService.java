package io.github.inankova.triage.review.internal;

import io.github.inankova.triage.issues.Category;
import io.github.inankova.triage.review.Decision;
import io.github.inankova.triage.review.ReviewDecision;
import io.github.inankova.triage.review.ReviewException;
import io.github.inankova.triage.review.ReviewException.Reason;
import io.github.inankova.triage.review.Reviews;
import io.github.inankova.triage.triage.TriageResults;
import io.github.inankova.triage.triage.TriagedIssueDetail;
import io.github.inankova.triage.triage.TriagedIssueDetail.Result;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * The rules of a review (ROADMAP P4.2). A reviewer decides on the newest classification of an issue, the one the page
 * shows, and decides once. Classifications are read through the triage module's public API.
 */
@Service
class ReviewService implements Reviews {

    private final TriageResults results;

    private final ReviewDecisionStore store;

    private final Clock clock;

    ReviewService(TriageResults results, ReviewDecisionStore store, Clock clock) {
        this.results = results;
        this.store = store;
        this.clock = clock;
    }

    @Override
    public ReviewDecision accept(String repo, int number, long resultId) {
        Result result = newest(repo, number, resultId);
        if (result.category() == null) {
            throw new ReviewException(
                    Reason.NO_ANSWER_TO_ACCEPT, "The model gave no answer for #" + number + "; correct it instead");
        }
        return save(number, resultId, Decision.ACCEPT, null);
    }

    @Override
    public ReviewDecision correct(String repo, int number, long resultId, Category category) {
        Objects.requireNonNull(category, "category");
        Result result = newest(repo, number, resultId);
        if (category == result.category()) {
            throw new ReviewException(
                    Reason.SAME_CATEGORY, "The model already said " + category + " for #" + number + "; accept it");
        }
        return save(number, resultId, Decision.CORRECT, category);
    }

    @Override
    public Optional<ReviewDecision> decisionFor(long resultId) {
        return store.find(resultId);
    }

    /** The issue's newest classification, if that is the one with {@code resultId}. */
    private Result newest(String repo, int number, long resultId) {
        TriagedIssueDetail issue = results.find(repo, number)
                .orElseThrow(() -> new ReviewException(Reason.NO_SUCH_RESULT, "No classification of #" + number));
        if (issue.latest().id() == resultId) {
            return issue.latest();
        }
        boolean older = issue.results().stream().anyMatch(result -> result.id() == resultId);
        if (older) {
            throw new ReviewException(
                    Reason.NOT_THE_NEWEST, "#" + number + " was classified again; reload the page to see the newest");
        }
        throw new ReviewException(Reason.NO_SUCH_RESULT, "#" + number + " has no classification " + resultId);
    }

    private ReviewDecision save(int number, long resultId, Decision decision, Category correctedCategory) {
        return store.save(resultId, decision, correctedCategory, clock.instant())
                .orElseThrow(() -> new ReviewException(
                        Reason.ALREADY_DECIDED, "Someone already decided on this classification of #" + number));
    }
}
