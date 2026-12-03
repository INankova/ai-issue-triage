package io.github.inankova.triage.review.internal;

import io.github.inankova.triage.issues.Category;
import io.github.inankova.triage.review.Decision;
import io.github.inankova.triage.review.ReviewAgreement;
import io.github.inankova.triage.review.ReviewDecision;
import io.github.inankova.triage.review.ReviewException;
import io.github.inankova.triage.review.ReviewException.Reason;
import io.github.inankova.triage.review.ReviewQueue;
import io.github.inankova.triage.review.ReviewedLabel;
import io.github.inankova.triage.review.Reviews;
import io.github.inankova.triage.triage.ClassificationRef;
import io.github.inankova.triage.triage.TriageFilter;
import io.github.inankova.triage.triage.TriageResults;
import io.github.inankova.triage.triage.TriageStatus;
import io.github.inankova.triage.triage.TriagedIssue;
import io.github.inankova.triage.triage.TriagedIssueDetail;
import io.github.inankova.triage.triage.TriagedIssueDetail.Result;
import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * The rules of a review (ROADMAP P4.2) and the review queue (P4.3). A reviewer decides on the newest classification
 * of an issue, the one the page shows, and decides once. Classifications are read through the triage module's public
 * API, so this module never queries {@code triage_result} itself.
 */
@Service
class ReviewService implements Reviews {

    /**
     * The review queue's order (P4.3): lowest confidence first, and invalid output, which has no confidence, before
     * everything. At equal confidence, the newer issue (higher number) first.
     */
    private static final Comparator<TriagedIssue> LEAST_CERTAIN_FIRST = Comparator.comparing(
                    TriagedIssue::confidence, Comparator.nullsFirst(Comparator.<Double>naturalOrder()))
            .thenComparing(TriagedIssue::number, Comparator.reverseOrder());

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

    @Override
    public ReviewQueue queue(String repo) {
        List<TriagedIssue> newest = results.list(repo, TriageFilter.ALL);
        Set<Long> decided =
                store.decided(newest.stream().map(TriagedIssue::resultId).toList());
        List<TriagedIssue> undecided = newest.stream()
                .filter(issue -> !decided.contains(issue.resultId()))
                .toList();
        List<TriagedIssue> waiting = undecided.stream()
                .filter(TriagedIssue::needsReview)
                .sorted(LEAST_CERTAIN_FIRST)
                .toList();
        int autoAccepted = (int) undecided.stream()
                .filter(issue -> issue.status() == TriageStatus.AUTO_ACCEPTED)
                .count();
        return new ReviewQueue(waiting, newest.size() - undecided.size(), autoAccepted);
    }

    @Override
    public ReviewAgreement agreement() {
        return store.agreement();
    }

    @Override
    public List<ReviewedLabel> reviewedLabels() {
        List<ReviewDecision> decisions = store.findAll();
        Map<Long, ClassificationRef> classifications =
                results
                        .classifications(decisions.stream()
                                .map(ReviewDecision::triageResultId)
                                .toList())
                        .stream()
                        .collect(Collectors.toMap(ClassificationRef::resultId, Function.identity()));
        // An issue classified again can have a decision on each classification; the newest one is its label.
        Map<Integer, ReviewedLabel> newestPerIssue = new TreeMap<>(); // sorted by issue number
        for (ReviewDecision decision : decisions) {
            ClassificationRef classification = classifications.get(decision.triageResultId());
            Category label =
                    decision.decision() == Decision.ACCEPT ? classification.category() : decision.correctedCategory();
            ReviewedLabel reviewed = new ReviewedLabel(
                    classification.number(),
                    label,
                    decision.decision(),
                    classification.category(),
                    decision.decidedAt());
            newestPerIssue.merge(
                    reviewed.number(),
                    reviewed,
                    (kept, other) -> other.decidedAt().isAfter(kept.decidedAt()) ? other : kept);
        }
        return List.copyOf(newestPerIssue.values());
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
