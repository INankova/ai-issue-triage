package io.github.inankova.triage.web;

import static io.github.inankova.triage.issues.Category.BUG;
import static io.github.inankova.triage.issues.Category.DOCUMENTATION;
import static io.github.inankova.triage.issues.Category.INVALID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import io.github.inankova.triage.review.Decision;
import io.github.inankova.triage.review.ReviewDecision;
import io.github.inankova.triage.review.Reviews;
import io.github.inankova.triage.triage.TriageFilter;
import io.github.inankova.triage.triage.TriageResults;
import io.github.inankova.triage.triage.TriageStatus;
import io.github.inankova.triage.triage.TriagedIssue;
import io.github.inankova.triage.triage.TriagedIssueDetail;
import io.github.inankova.triage.triage.TriagedIssueDetail.Result;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * The read-only JSON API over the classified issues (ROADMAP P8.9), with the data stubbed. It returns what the pages
 * show, without the issue text, and answers an error as a Problem Detail (RFC 9457).
 */
@WebMvcTest(IssuesApiController.class)
@Import(SecurityConfiguration.class)
class IssuesApiControllerTests {

    private static final String REPO = "spring-projects/spring-boot";

    private static final Instant CLASSIFIED = Instant.parse("2026-12-01T16:06:00Z");

    private static final Instant EARLIER = Instant.parse("2026-11-30T09:00:00Z");

    private final MockMvcTester mvc;

    @MockitoBean
    private TriageResults results;

    @MockitoBean
    private Reviews reviews; // no decision unless a test stubs one: Mockito answers an empty Optional

    IssuesApiControllerTests(@Autowired MockMvcTester mvc) {
        this.mvc = mvc;
    }

    @Test
    void listsTheNewestClassificationOfEachIssue() {
        given(results.list(REPO, TriageFilter.ALL))
                .willReturn(List.of(new TriagedIssue(
                        52924,
                        "Support a custom banner",
                        BUG,
                        INVALID,
                        0.8,
                        TriageStatus.NEEDS_REVIEW,
                        CLASSIFIED,
                        7)));

        MvcTestResult response = mvc.get().uri("/api/issues").exchange();

        assertThat(response).hasStatusOk().hasContentType(MediaType.APPLICATION_JSON);
        // Strict: a field more, such as the database id resultId, fails the test.
        assertThat(response).bodyJson().isStrictlyEqualTo("""
                [{"number": 52924, "title": "Support a custom banner", "predicted": "BUG", "actual": "INVALID",
                  "confidence": 0.8, "status": "NEEDS_REVIEW", "classifiedAt": "2026-12-01T16:06:00Z",
                  "disagrees": true}]
                """);
    }

    @Test
    void passesTheFilterOn() {
        given(results.list(REPO, TriageFilter.DISAGREEMENTS)).willReturn(List.of());

        assertThat(mvc.get().uri("/api/issues?filter=disagreements").exchange())
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("[]");
        verify(results).list(REPO, TriageFilter.DISAGREEMENTS);
    }

    @Test
    void refusesAnUnknownFilterWithAProblem() {
        MvcTestResult response = mvc.get().uri("/api/issues?filter=everything").exchange();

        assertThat(response).hasStatus(HttpStatus.BAD_REQUEST).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(response).bodyJson().extractingPath("$.status").isEqualTo(400);
        assertThat(response).bodyJson().extractingPath("$.detail").asString().contains("Unknown filter");
    }

    @Test
    void showsAnIssueTheModelCouldNotClassify() {
        given(results.list(REPO, TriageFilter.ALL))
                .willReturn(List.of(new TriagedIssue(
                        52925, "Build fails", null, BUG, null, TriageStatus.INVALID_OUTPUT, CLASSIFIED, 8)));

        assertThat(mvc.get().uri("/api/issues").exchange()).bodyJson().isStrictlyEqualTo("""
                [{"number": 52925, "title": "Build fails", "predicted": null, "actual": "BUG", "confidence": null,
                  "status": "INVALID_OUTPUT", "classifiedAt": "2026-12-01T16:06:00Z", "disagrees": false}]
                """);
    }

    @Test
    void returnsOneIssueWithItsClassificationsAndReview() {
        given(results.find(REPO, 52924)).willReturn(Optional.of(detail()));
        given(reviews.decisionFor(8))
                .willReturn(Optional.of(new ReviewDecision(1, 8, Decision.CORRECT, DOCUMENTATION, CLASSIFIED)));

        MvcTestResult response = mvc.get().uri("/api/issues/52924").exchange();

        assertThat(response).hasStatusOk().hasContentType(MediaType.APPLICATION_JSON);
        // Strict, so the issue text (the detail's body) and the database ids can't slip in.
        assertThat(response).bodyJson().isStrictlyEqualTo("""
                {"number": 52924, "title": "Support a custom banner",
                 "htmlUrl": "https://github.com/spring-projects/spring-boot/issues/52924",
                 "labels": ["type: documentation"], "actual": "DOCUMENTATION",
                 "classifications": [
                   {"category": "BUG", "regression": false, "confidence": 0.8, "rationale": "A startup failure",
                    "status": "NEEDS_REVIEW", "model": "llama3.2", "promptVersion": "v4",
                    "classifiedAt": "2026-12-01T16:06:00Z"},
                   {"category": null, "regression": null, "confidence": null, "rationale": null,
                    "status": "INVALID_OUTPUT", "model": "llama3.2", "promptVersion": "v1",
                    "classifiedAt": "2026-11-30T09:00:00Z"}],
                 "review": {"decision": "CORRECT", "correctedCategory": "DOCUMENTATION"}}
                """);
    }

    @Test
    void hasNoReviewBeforeOne() {
        given(results.find(REPO, 52924)).willReturn(Optional.of(detail()));

        assertThat(mvc.get().uri("/api/issues/52924").exchange())
                .bodyJson()
                .extractingPath("$.review")
                .isNull();
    }

    @Test
    void answersAnUnknownIssueWith404Problem() {
        MvcTestResult response = mvc.get().uri("/api/issues/999999").exchange();

        assertThat(response).hasStatus(HttpStatus.NOT_FOUND).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(response).bodyJson().extractingPath("$.detail").isEqualTo("No classification of #999999");
    }

    @Test
    void answersANonNumericIssueWith400Problem() {
        assertThat(mvc.get().uri("/api/issues/abc").exchange())
                .hasStatus(HttpStatus.BAD_REQUEST)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
    }

    /** Issue #52924 with two classifications, newest first; the older one's output stayed invalid. */
    private static TriagedIssueDetail detail() {
        return new TriagedIssueDetail(
                52924,
                "Support a custom banner",
                "The issue text, which the API leaves out",
                "https://github.com/spring-projects/spring-boot/issues/52924",
                List.of("type: documentation"),
                DOCUMENTATION,
                List.of(
                        new Result(
                                8,
                                BUG,
                                false,
                                0.8,
                                "A startup failure",
                                TriageStatus.NEEDS_REVIEW,
                                null,
                                "llama3.2",
                                "v4",
                                1,
                                CLASSIFIED),
                        new Result(
                                7,
                                null,
                                null,
                                null,
                                null,
                                TriageStatus.INVALID_OUTPUT,
                                "No JSON in the answer",
                                "llama3.2",
                                "v1",
                                2,
                                EARLIER)));
    }
}
