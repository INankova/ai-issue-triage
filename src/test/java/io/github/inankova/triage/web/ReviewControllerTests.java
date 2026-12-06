package io.github.inankova.triage.web;

import static io.github.inankova.triage.issues.Category.BUG;
import static io.github.inankova.triage.issues.Category.DOCUMENTATION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import io.github.inankova.triage.review.Decision;
import io.github.inankova.triage.review.ReviewDecision;
import io.github.inankova.triage.review.ReviewException;
import io.github.inankova.triage.review.ReviewException.Reason;
import io.github.inankova.triage.review.ReviewQueue;
import io.github.inankova.triage.review.Reviews;
import io.github.inankova.triage.triage.TriageStatus;
import io.github.inankova.triage.triage.TriagedIssue;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Accepting or correcting a classification from the issue page (ROADMAP P4.2). htmx sends {@code HX-Request: true}
 * and gets back only the review panel; a plain form post is redirected back to the issue page.
 */
@WebMvcTest(ReviewController.class)
@Import({ViewFormats.class, SecurityConfiguration.class})
@WithMockUser(roles = "REVIEWER") // signed in, so these tests are about the actions; SecurityTests covers who may act
class ReviewControllerTests {

    private static final String REPO = "spring-projects/spring-boot";

    private static final Instant DECIDED = Instant.parse("2026-12-03T09:30:00Z");

    private final MockMvcTester mvc;

    @MockitoBean
    private Reviews reviews;

    ReviewControllerTests(@Autowired MockMvcTester mvc) {
        this.mvc = mvc;
    }

    @BeforeEach
    void nothingElseWaits() {
        // After a decision the panel offers the next issue in the queue (P8.7); unless a test says otherwise, none.
        given(reviews.queue(REPO)).willReturn(new ReviewQueue(List.of(), 1, 0));
    }

    @Test
    void acceptsAndLinksTheNextIssueInTheQueue() {
        given(reviews.accept(REPO, 102, 7)).willReturn(new ReviewDecision(1, 7, Decision.ACCEPT, null, DECIDED));
        given(reviews.queue(REPO))
                .willReturn(new ReviewQueue(
                        List.of(new TriagedIssue(
                                103, "Port setting ignored", BUG, null, 0.4, TriageStatus.NEEDS_REVIEW, DECIDED, 9)),
                        1,
                        0));

        assertThat(mvc.post()
                        .uri("/issues/102/results/7/accept")
                        .with(csrf())
                        .header("HX-Request", "true")
                        .exchange())
                .bodyText()
                .contains("Next in queue →")
                .contains("href=\"/issues/103\"")
                .contains("Port setting ignored");
    }

    @Test
    void saysSoWhenTheQueueIsEmptyAfterADecision() {
        given(reviews.accept(REPO, 102, 7)).willReturn(new ReviewDecision(1, 7, Decision.ACCEPT, null, DECIDED));

        assertThat(mvc.post()
                        .uri("/issues/102/results/7/accept")
                        .with(csrf())
                        .header("HX-Request", "true")
                        .exchange())
                .bodyText()
                .contains("The review queue is empty.")
                .doesNotContain("Next in queue");
    }

    @Test
    void acceptsAndAnswersHtmxWithTheReviewPanelOnly() {
        given(reviews.accept(REPO, 102, 7)).willReturn(new ReviewDecision(1, 7, Decision.ACCEPT, null, DECIDED));

        MvcTestResult panel = mvc.post()
                .uri("/issues/102/results/7/accept")
                .with(csrf())
                .header("HX-Request", "true")
                .exchange();

        assertThat(panel).hasStatusOk().hasViewName("issues/review :: panel");
        assertThat(panel)
                .bodyText()
                .contains("id=\"review\"")
                .contains("Accepted")
                .contains("2026-12-03 09:30 UTC")
                .doesNotContain("<html"); // a fragment, not a whole page
    }

    @Test
    void correctsAndAnswersHtmxWithTheReviewPanelOnly() {
        given(reviews.correct(REPO, 102, 7, DOCUMENTATION))
                .willReturn(new ReviewDecision(1, 7, Decision.CORRECT, DOCUMENTATION, DECIDED));

        MvcTestResult panel = mvc.post()
                .uri("/issues/102/results/7/correct")
                .with(csrf())
                .param("category", "DOCUMENTATION")
                .header("HX-Request", "true")
                .exchange();

        assertThat(panel).hasStatusOk().hasViewName("issues/review :: panel");
        // A reviewer's correction is a human's category: a neutral chip, in words (P8.7).
        assertThat(panel).bodyText().contains("Corrected to <span class=\"chip-human\">Documentation</span>");
    }

    @Test
    void redirectsAPlainFormPostBackToTheIssue() {
        // Without JavaScript the form still works: post, then redirect, then the browser loads the page again.
        given(reviews.accept(REPO, 102, 7)).willReturn(new ReviewDecision(1, 7, Decision.ACCEPT, null, DECIDED));

        assertThat(mvc.post().uri("/issues/102/results/7/accept").with(csrf()).exchange())
                .hasStatus(HttpStatus.FOUND)
                .hasRedirectedUrl("/issues/102");
        then(reviews).should().accept(REPO, 102, 7);
    }

    @Test
    void refusesACategoryItDoesNotKnow() {
        assertThat(mvc.post()
                        .uri("/issues/102/results/7/correct")
                        .with(csrf())
                        .param("category", "SPAM")
                        .exchange())
                .hasStatus(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(reviews);
    }

    @ParameterizedTest
    @CsvSource({
        "NO_SUCH_RESULT, 404",
        "NOT_THE_NEWEST, 409",
        "ALREADY_DECIDED, 409",
        "NO_ANSWER_TO_ACCEPT, 409",
        "SAME_CATEGORY, 400"
    })
    void answersARefusalWithAStatusCode(Reason reason, int status) {
        given(reviews.accept(REPO, 102, 7)).willThrow(new ReviewException(reason, "Refused: " + reason));

        MvcTestResult answer = mvc.post()
                .uri("/issues/102/results/7/accept")
                .with(csrf())
                .header("HX-Request", "true")
                .exchange();

        assertThat(answer).hasStatus(status);
        assertThat(answer).bodyText().isEqualTo("Refused: " + reason);
    }
}
