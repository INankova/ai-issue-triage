package io.github.inankova.triage.review.internal;

import static io.github.inankova.triage.issues.Category.BUG;
import static io.github.inankova.triage.issues.Category.DOCUMENTATION;
import static io.github.inankova.triage.issues.Category.QUESTION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.inankova.triage.issues.Category;
import io.github.inankova.triage.review.Decision;
import io.github.inankova.triage.review.ReviewAgreement;
import io.github.inankova.triage.review.ReviewDecision;
import io.github.inankova.triage.review.ReviewException;
import io.github.inankova.triage.review.ReviewException.Reason;
import io.github.inankova.triage.review.ReviewQueue;
import io.github.inankova.triage.review.ReviewedLabel;
import io.github.inankova.triage.triage.ClassificationRef;
import io.github.inankova.triage.triage.TriageFilter;
import io.github.inankova.triage.triage.TriageResults;
import io.github.inankova.triage.triage.TriageStatus;
import io.github.inankova.triage.triage.TriagedIssue;
import io.github.inankova.triage.triage.TriagedIssueDetail;
import io.github.inankova.triage.triage.TriagedIssueDetail.Result;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The rules for accepting or correcting a classification, and the review queue, with the data stubbed (P4.2, P4.3). */
class ReviewServiceTests {

    private static final String REPO = "spring-projects/spring-boot";

    private static final Instant NOW = Instant.parse("2026-12-03T09:30:00Z");

    private final TriageResults results = mock(TriageResults.class);

    private final ReviewDecisionStore store = mock(ReviewDecisionStore.class);

    private final ReviewService reviews = new ReviewService(results, store, Clock.fixed(NOW, ZoneOffset.UTC));

    /**
     * Two issues:
     *
     * <ul>
     *   <li>#102, classified twice: result 6 said QUESTION, then result 7 said BUG; 7 is the newest;
     *   <li>#103, whose output stayed invalid (result 9): there is no answer to accept.
     * </ul>
     */
    @BeforeEach
    void stubTheClassifications() {
        given(results.find(REPO, 102)).willReturn(Optional.of(issue(102, valid(7, BUG), valid(6, QUESTION))));
        given(results.find(REPO, 103)).willReturn(Optional.of(issue(103, invalid(9))));
        given(results.find(REPO, 999)).willReturn(Optional.empty());
    }

    @Test
    void acceptsTheNewestClassification() {
        ReviewDecision accepted = new ReviewDecision(1, 7, Decision.ACCEPT, null, NOW);
        given(store.save(7, Decision.ACCEPT, null, NOW)).willReturn(Optional.of(accepted));

        assertThat(reviews.accept(REPO, 102, 7)).isEqualTo(accepted);
    }

    @Test
    void correctsTheNewestClassificationToAnotherCategory() {
        ReviewDecision corrected = new ReviewDecision(1, 7, Decision.CORRECT, DOCUMENTATION, NOW);
        given(store.save(7, Decision.CORRECT, DOCUMENTATION, NOW)).willReturn(Optional.of(corrected));

        assertThat(reviews.correct(REPO, 102, 7, DOCUMENTATION)).isEqualTo(corrected);
    }

    @Test
    void correctsAnInvalidOutputToo() {
        // With no answer to accept, a correction is the only way to give the issue a category.
        ReviewDecision corrected = new ReviewDecision(1, 9, Decision.CORRECT, QUESTION, NOW);
        given(store.save(9, Decision.CORRECT, QUESTION, NOW)).willReturn(Optional.of(corrected));

        assertThat(reviews.correct(REPO, 103, 9, QUESTION)).isEqualTo(corrected);
    }

    @Test
    void refusesAnOlderClassification() {
        // A reviewer decides on what the page shows, which is the newest classification.
        assertThat(refusal(() -> reviews.accept(REPO, 102, 6))).isEqualTo(Reason.NOT_THE_NEWEST);
        verifyNoInteractions(store);
    }

    @Test
    void refusesAClassificationOfAnotherIssue() {
        assertThat(refusal(() -> reviews.accept(REPO, 102, 9))).isEqualTo(Reason.NO_SUCH_RESULT);
        verifyNoInteractions(store);
    }

    @Test
    void refusesAnIssueThatWasNeverClassified() {
        assertThat(refusal(() -> reviews.correct(REPO, 999, 1, BUG))).isEqualTo(Reason.NO_SUCH_RESULT);
        verifyNoInteractions(store);
    }

    @Test
    void refusesToAcceptWhenTheModelGaveNoAnswer() {
        assertThat(refusal(() -> reviews.accept(REPO, 103, 9))).isEqualTo(Reason.NO_ANSWER_TO_ACCEPT);
        verifyNoInteractions(store);
    }

    @Test
    void refusesACorrectionToTheCategoryTheModelAlreadyGave() {
        // That is an acceptance; storing it as a correction would count as a disagreement (P4.4).
        assertThat(refusal(() -> reviews.correct(REPO, 102, 7, BUG))).isEqualTo(Reason.SAME_CATEGORY);
        verifyNoInteractions(store);
    }

    @Test
    void refusesASecondDecision() {
        given(store.save(7, Decision.ACCEPT, null, NOW)).willReturn(Optional.empty()); // one is stored already

        assertThat(refusal(() -> reviews.accept(REPO, 102, 7))).isEqualTo(Reason.ALREADY_DECIDED);
    }

    @Test
    void queuesWhatWaitsForAReviewerLeastCertainFirst() {
        // The newest classification of each issue, as the issues page lists them (highest number first).
        given(results.list(REPO, TriageFilter.ALL))
                .willReturn(List.of(
                        row(116, 26, 0.97, TriageStatus.AUTO_ACCEPTED), // reviewed anyway
                        row(115, 25, 0.3, TriageStatus.NEEDS_REVIEW), // reviewed
                        row(114, 24, 0.4, TriageStatus.NEEDS_REVIEW),
                        row(113, 23, null, TriageStatus.INVALID_OUTPUT),
                        row(112, 22, 0.4, TriageStatus.NEEDS_REVIEW),
                        row(111, 21, 0.8, TriageStatus.NEEDS_REVIEW),
                        row(110, 20, 0.95, TriageStatus.AUTO_ACCEPTED)));
        given(store.decided(List.of(26L, 25L, 24L, 23L, 22L, 21L, 20L))).willReturn(Set.of(26L, 25L));

        ReviewQueue queue = reviews.queue(REPO);

        // No answer at all is the least certain; at equal confidence the newer issue comes first.
        assertThat(queue.waiting()).extracting(TriagedIssue::number).containsExactly(113, 114, 112, 111);
        assertThat(queue.needsReview()).isEqualTo(3);
        assertThat(queue.invalidOutput()).isEqualTo(1);
        assertThat(queue.reviewed()).isEqualTo(2);
        assertThat(queue.autoAccepted()).isEqualTo(1); // #110; #116 counts as reviewed
    }

    @Test
    void queuesNothingWhenNothingIsClassified() {
        given(results.list(REPO, TriageFilter.ALL)).willReturn(List.of());

        ReviewQueue queue = reviews.queue(REPO);

        assertThat(queue.waiting()).isEmpty();
        assertThat(queue.reviewed()).isZero();
        assertThat(queue.autoAccepted()).isZero();
    }

    @Test
    void givesOneReviewedLabelPerIssueFromTheNewestDecision() {
        // #102 was decided twice (result 6, then result 7 after it was classified again); #103 had no valid answer.
        Instant earlier = NOW.minusSeconds(3600);
        given(store.findAll())
                .willReturn(List.of(
                        new ReviewDecision(1, 6, Decision.CORRECT, BUG, earlier),
                        new ReviewDecision(2, 9, Decision.CORRECT, QUESTION, earlier),
                        new ReviewDecision(3, 7, Decision.ACCEPT, null, NOW)));
        given(results.classifications(List.of(6L, 9L, 7L)))
                .willReturn(List.of(
                        new ClassificationRef(6, 102, QUESTION),
                        new ClassificationRef(9, 103, null),
                        new ClassificationRef(7, 102, BUG)));

        assertThat(reviews.reviewedLabels())
                .containsExactly(
                        // accepted: the label is the model's category
                        new ReviewedLabel(102, BUG, Decision.ACCEPT, BUG, NOW),
                        // corrected: the label is the reviewer's category; the model gave none
                        new ReviewedLabel(103, QUESTION, Decision.CORRECT, null, earlier));
    }

    @Test
    void givesNoReviewedLabelsBeforeTheFirstReview() {
        given(store.findAll()).willReturn(List.of());

        assertThat(reviews.reviewedLabels()).isEmpty();
    }

    @Test
    void countsHowOftenReviewersAgreedWithTheModel() {
        given(store.agreement()).willReturn(new ReviewAgreement(3, 1));

        assertThat(reviews.agreement()).isEqualTo(new ReviewAgreement(3, 1));
    }

    @Test
    void findsTheDecisionOnAClassification() {
        ReviewDecision accepted = new ReviewDecision(1, 7, Decision.ACCEPT, null, NOW);
        given(store.find(7)).willReturn(Optional.of(accepted));

        assertThat(reviews.decisionFor(7)).contains(accepted);
        assertThat(reviews.decisionFor(6)).isEmpty();
    }

    private static Reason refusal(ThrowingCallable call) {
        return catchThrowableOfType(ReviewException.class, call).reason();
    }

    /** A row of the issues page; the categories don't matter to the queue. */
    private static TriagedIssue row(int number, long resultId, Double confidence, TriageStatus status) {
        Category predicted = status == TriageStatus.INVALID_OUTPUT ? null : BUG;
        return new TriagedIssue(number, "Title of #" + number, predicted, BUG, confidence, status, NOW, resultId);
    }

    private static TriagedIssueDetail issue(int number, Result... newestFirst) {
        return new TriagedIssueDetail(
                number,
                "Title of #" + number,
                "Body of #" + number,
                "https://github.com/spring-projects/spring-boot/issues/" + number,
                List.of(),
                null,
                List.of(newestFirst));
    }

    private static Result valid(long id, Category category) {
        return new Result(
                id,
                category,
                false,
                0.6,
                "Rationale for " + category + ".",
                TriageStatus.NEEDS_REVIEW,
                null,
                "llama3.2",
                "v1",
                1,
                NOW);
    }

    private static Result invalid(long id) {
        return new Result(
                id,
                null,
                null,
                null,
                null,
                TriageStatus.INVALID_OUTPUT,
                "the answer contains no JSON object",
                "llama3.2",
                "v1",
                2,
                NOW);
    }
}
