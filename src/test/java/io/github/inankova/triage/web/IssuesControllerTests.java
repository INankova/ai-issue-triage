package io.github.inankova.triage.web;

import static io.github.inankova.triage.issues.Category.BUG;
import static io.github.inankova.triage.issues.Category.DOCUMENTATION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import io.github.inankova.triage.issues.Category;
import io.github.inankova.triage.replies.ReplyDraft;
import io.github.inankova.triage.replies.ReplyDraft.Status;
import io.github.inankova.triage.replies.ReplyKind;
import io.github.inankova.triage.replies.ReplyReviews;
import io.github.inankova.triage.replies.StoredReply;
import io.github.inankova.triage.review.Decision;
import io.github.inankova.triage.review.ReviewDecision;
import io.github.inankova.triage.review.ReviewQueue;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * The issues page and the issue detail page with its review and reply panels, with the data stubbed (ROADMAP P4.1,
 * P4.2, P7.3). The panels' forms show only to a signed-in reviewer (P4.5).
 */
@WebMvcTest(IssuesController.class)
@Import({ViewFormats.class, SecurityConfiguration.class})
class IssuesControllerTests {

    private static final String REPO = "spring-projects/spring-boot";

    private static final Instant CLASSIFIED = Instant.parse("2026-12-01T10:05:00Z");

    private static final TriagedIssue AGREES = new TriagedIssue(
            101, "Startup fails after upgrade", BUG, BUG, 0.9, TriageStatus.NEEDS_REVIEW, CLASSIFIED, 6);

    private static final TriagedIssue DISAGREES = new TriagedIssue(
            102, "Wrong default in the docs", BUG, DOCUMENTATION, 0.6, TriageStatus.NEEDS_REVIEW, CLASSIFIED, 7);

    private final MockMvcTester mvc;

    @MockitoBean
    private TriageResults results;

    @MockitoBean
    private Reviews reviews; // no decision unless a test stubs one: Mockito answers an empty Optional

    @MockitoBean
    private ReplyReviews replies; // no reply draft unless a test stubs one

    IssuesControllerTests(@Autowired MockMvcTester mvc) {
        this.mvc = mvc;
    }

    @BeforeEach
    void nothingElseWaits() {
        // A decided issue's page offers the next issue in the queue (P8.7); unless a test says otherwise, none.
        given(reviews.queue(REPO)).willReturn(new ReviewQueue(List.of(), 1, 0));
    }

    @Test
    void linksTheNextIssueOnceThisOneIsDecided() {
        given(results.find(REPO, 102)).willReturn(Optional.of(detail("Wrong default in the docs", "Body text")));
        given(reviews.decisionFor(7))
                .willReturn(Optional.of(new ReviewDecision(1, 7, Decision.ACCEPT, null, CLASSIFIED)));
        given(reviews.queue(REPO)).willReturn(new ReviewQueue(List.of(AGREES), 1, 0));

        assertThat(mvc.get().uri("/issues/102").exchange())
                .bodyText()
                .contains("Next in queue →")
                .contains("href=\"/issues/101\"")
                .contains("Startup fails after upgrade");
    }

    @Test
    void linksNoNextIssueBeforeADecision() {
        given(results.find(REPO, 102)).willReturn(Optional.of(detail("Wrong default in the docs", "Body text")));
        given(reviews.queue(REPO)).willReturn(new ReviewQueue(List.of(AGREES), 0, 0));

        assertThat(mvc.get().uri("/issues/102").exchange())
                .bodyText()
                .doesNotContain("Next in queue")
                .doesNotContain("The review queue is empty.");
    }

    @Test
    void listsClassifiedIssuesWithPredictedAndActualCategory() {
        given(results.list(REPO, TriageFilter.ALL)).willReturn(List.of(DISAGREES, AGREES));

        MvcTestResult page = mvc.get().uri("/issues").exchange();

        assertThat(page).hasStatusOk().hasViewName("issues/list");
        assertThat(page)
                .bodyText()
                .contains("Startup fails after upgrade")
                .contains("Wrong default in the docs")
                // the model's category and the maintainers' look different, and read as words (P8.7)
                .contains("<span class=\"chip-model\"><span aria-hidden=\"true\">✦</span> Bug</span>")
                .contains("<span class=\"chip-human\">Documentation</span>")
                .contains("<span class=\"confidence\">0.60</span>")
                .doesNotContain(">DOCUMENTATION<")
                .contains("2026-12-01 10:05 UTC")
                .contains("href=\"/issues/102\"")
                .contains("class=\"disagrees\"") // the disagreement is marked
                // not by colour alone: a sign everyone sees, and words for a screen reader (P8.6)
                .contains("<span class=\"differs\" aria-hidden=\"true\">≠</span>")
                .contains("<span class=\"visually-hidden\">differs from the model</span>")
                .contains(">Needs review<") // a status reads as words, not as its constant (P8.6)
                .doesNotContain(">NEEDS_REVIEW<")
                .contains("href=\"/queue\"") // the header links to the review queue
                .contains("href=\"/login\"") // and offers a visitor to sign in
                .contains("href=\"https://github.com/INankova/ai-issue-triage\"") // and to the code (P8.6)
                .contains("<a href=\"/issues\" aria-current=\"page\">Issues</a>") // and says which page this is
                // a failed htmx action shows its reason here, instead of failing silently (P8.7)
                .contains("<div id=\"notice\" class=\"notice error\" role=\"alert\" hidden></div>")
                .contains("src=\"/js/notice.js\"");
    }

    @Test
    void filtersByDisagreementsOrByWhatNeedsReview() {
        given(results.list(REPO, TriageFilter.DISAGREEMENTS)).willReturn(List.of(DISAGREES));
        given(results.list(REPO, TriageFilter.NEEDS_REVIEW)).willReturn(List.of(DISAGREES, AGREES));

        assertThat(mvc.get().uri("/issues?filter=disagreements").exchange())
                .bodyText()
                .contains("Wrong default in the docs")
                .doesNotContain("Startup fails after upgrade");
        assertThat(mvc.get().uri("/issues?filter=needs-review").exchange())
                .bodyText()
                .contains("Startup fails after upgrade");
    }

    @Test
    void refusesAFilterItDoesNotKnow() {
        assertThat(mvc.get().uri("/issues?filter=everything").exchange()).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void showsAnIssueWithTheModelsRationale() {
        given(results.find(REPO, 102)).willReturn(Optional.of(detail("Wrong default in the docs", "Body text")));

        MvcTestResult page = mvc.get().uri("/issues/102").exchange();

        assertThat(page).hasStatusOk().hasViewName("issues/detail");
        assertThat(page)
                .bodyText()
                .contains("Wrong default in the docs")
                .contains("The docs describe the wrong default.")
                .contains("llama3.2")
                .contains("https://github.com/spring-projects/spring-boot/issues/102")
                // the similar-issues panel loads separately, with htmx, so the page doesn't wait for the search (P5.3)
                .contains("hx-get=\"/issues/102/similar\"")
                .contains("hx-trigger=\"load\"");
    }

    @Test
    void showsTheIssueTextBeforeTheModelsAnswer() {
        // A reviewer reads the issue first and then judges the answer (P8.6).
        given(results.find(REPO, 102)).willReturn(Optional.of(detail("Wrong default in the docs", "Body text")));

        assertThat(mvc.get().uri("/issues/102").exchange())
                .bodyText()
                .containsSubsequence("<h2>Issue text</h2>", "Body text", "Model suggests", "Maintainers")
                .contains(">Needs review<")
                .contains("llama3.2, prompt v1, 1 attempt, 2026-12-01 10:05 UTC")
                .doesNotContain("attempt(s)");
    }

    @Test
    void showsTheConfidenceAsABarAndInWords() {
        // The bar is for the eye; the number next to it is what a screen reader reads (P8.7).
        given(results.find(REPO, 102)).willReturn(Optional.of(detail("Wrong default in the docs", "Body text")));

        assertThat(mvc.get().uri("/issues/102").exchange())
                .bodyText()
                .contains("<span class=\"meter\" aria-hidden=\"true\"><span style=\"width: 60%\"></span></span>")
                .contains("Confidence 0.60 · regression: no");
    }

    @Test
    void saysWhetherTheModelAgreesWithTheMaintainers() {
        given(results.find(REPO, 102)).willReturn(Optional.of(detail("Wrong default in the docs", "Body text")));
        given(results.find(REPO, 101)).willReturn(Optional.of(detail(101, BUG)));

        assertThat(mvc.get().uri("/issues/102").exchange())
                .bodyText()
                .contains("≠ The model and the maintainers differ")
                .doesNotContain("✓ They agree");
        assertThat(mvc.get().uri("/issues/101").exchange())
                .bodyText()
                .contains("✓ They agree")
                .doesNotContain("≠ The model and the maintainers differ");
    }

    @Test
    void opensTheSimilarIssuesTabFirst() {
        given(results.find(REPO, 102)).willReturn(Optional.of(detail("Wrong default in the docs", "Body text")));

        assertThat(mvc.get().uri("/issues/102").exchange())
                .bodyText()
                .contains("id=\"tab-similar\" class=\"tab-input\" checked=\"checked\"")
                .doesNotContain("id=\"tab-reply\" class=\"tab-input\" checked");
    }

    @Test
    void opensTheReplyTabWhenDraftingFailed() {
        // Without JavaScript a failed draft comes back as a flash attribute after the redirect (P7.3); its tab opens,
        // so the error isn't hidden behind another tab (P8.7).
        given(results.find(REPO, 102)).willReturn(Optional.of(detail("Wrong default in the docs", "Body text")));

        assertThat(mvc.get()
                        .uri("/issues/102")
                        .flashAttr("replyError", "The model call failed.")
                        .exchange())
                .bodyText()
                .contains("id=\"tab-reply\" class=\"tab-input\" checked=\"checked\"")
                .doesNotContain("id=\"tab-similar\" class=\"tab-input\" checked")
                .contains("The model call failed.");
    }

    @Test
    void saysThereAreNoEarlierClassifications() {
        given(results.find(REPO, 102)).willReturn(Optional.of(detail("Wrong default in the docs", "Body text")));

        assertThat(mvc.get().uri("/issues/102").exchange()).bodyText().contains("No earlier classifications.");
    }

    @Test
    void answers404ForAnIssueWithoutResults() {
        given(results.find(REPO, 999)).willReturn(Optional.empty());

        assertThat(mvc.get().uri("/issues/999").exchange()).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void escapesHtmlThatComesFromTheIssue() {
        // Issue text is untrusted: a title or body with markup must show as text, never run as a script.
        given(results.find(REPO, 102))
                .willReturn(Optional.of(detail("<script>alert('x')</script>", "<img src=x onerror=alert(1)>")));

        assertThat(mvc.get().uri("/issues/102").exchange())
                .bodyText()
                .contains("&lt;script&gt;alert(&#39;x&#39;)&lt;/script&gt;")
                .contains("&lt;img src=x onerror=alert(1)&gt;")
                .doesNotContain("<script>alert");
    }

    @Test
    @WithMockUser(roles = "REVIEWER")
    void offersAReviewerToAcceptOrCorrectTheNewestClassificationUntilSomeoneDecides() {
        given(results.find(REPO, 102)).willReturn(Optional.of(detail("Wrong default in the docs", "Body text")));

        assertThat(mvc.get().uri("/issues/102").exchange())
                .bodyText()
                .contains("id=\"review\"")
                .contains("hx-post=\"/issues/102/results/7/accept\"")
                .contains("action=\"/issues/102/results/7/accept\"") // works without JavaScript too
                .contains("hx-post=\"/issues/102/results/7/correct\"")
                .contains("name=\"_csrf\"") // each form carries the CSRF token, and htmx sends it with the form
                .contains(">Accept Bug<") // categories read as words; the form still sends the enum's name (P8.7)
                .contains("<option value=\"DOCUMENTATION\">Documentation</option>")
                .doesNotContain("<option value=\"BUG\""); // the model's own answer is not a correction
    }

    @Test
    void asksAVisitorToSignInBeforeReviewing() {
        given(results.find(REPO, 102)).willReturn(Optional.of(detail("Wrong default in the docs", "Body text")));

        assertThat(mvc.get().uri("/issues/102").exchange())
                .bodyText()
                .contains("id=\"review\"")
                .contains("Sign in")
                .contains("href=\"/login\"")
                .doesNotContain("hx-post");
    }

    @Test
    @WithMockUser(username = "alice", roles = "REVIEWER")
    void showsWhoIsSignedInWithAWayToSignOut() {
        given(results.list(REPO, TriageFilter.ALL)).willReturn(List.of());

        assertThat(mvc.get().uri("/issues").exchange())
                .bodyText()
                .contains("alice")
                .contains("action=\"/logout\"")
                .doesNotContain("href=\"/login\"");
    }

    @Test
    @WithMockUser(roles = "REVIEWER")
    void offersOnlyACorrectionWhenTheModelGaveNoAnswer() {
        given(results.find(REPO, 102)).willReturn(Optional.of(detailWithInvalidOutput()));

        assertThat(mvc.get().uri("/issues/102").exchange())
                .bodyText()
                .doesNotContain("/issues/102/results/8/accept")
                .contains("hx-post=\"/issues/102/results/8/correct\"")
                .contains("<option value=\"BUG\"")
                .contains("No answer")
                .contains("Save correction")
                .doesNotContain(">Accept ")
                // no category from the model, so nothing to compare with the maintainers'
                .doesNotContain("The model and the maintainers differ")
                .doesNotContain("They agree");
    }

    @Test
    void showsTheDecisionInsteadOfTheFormsOnceMade() {
        given(results.find(REPO, 102)).willReturn(Optional.of(detail("Wrong default in the docs", "Body text")));
        given(reviews.decisionFor(7))
                .willReturn(Optional.of(new ReviewDecision(
                        1, 7, Decision.CORRECT, DOCUMENTATION, Instant.parse("2026-12-03T09:30:00Z"))));

        assertThat(mvc.get().uri("/issues/102").exchange())
                .bodyText()
                .contains("Corrected to")
                .contains("2026-12-03 09:30 UTC")
                .doesNotContain("hx-post");
    }

    @Test
    @WithMockUser(roles = "REVIEWER")
    void offersAReviewerToDraftAReplyWhileThereIsNone() {
        given(results.find(REPO, 102)).willReturn(Optional.of(detail("Wrong default in the docs", "Body text")));

        assertThat(mvc.get().uri("/issues/102").exchange())
                .bodyText()
                .contains("id=\"reply\"")
                .contains("No reply drafted yet.")
                .contains("hx-post=\"/issues/102/replies\"")
                .contains("action=\"/issues/102/replies\""); // works without JavaScript too
    }

    @Test
    void showsAVisitorTheNewestReplyDraftButNoActions() {
        given(results.find(REPO, 102)).willReturn(Optional.of(detail("Wrong default in the docs", "Body text")));
        ReplyDraft draft = new ReplyDraft(
                102,
                Status.DRAFT,
                ReplyKind.NEEDS_INFO,
                "Which Spring Boot version do you use?",
                List.of(),
                List.of(),
                null,
                3L,
                "llama3.2",
                "v1",
                1);
        given(replies.newest(REPO, 102))
                .willReturn(Optional.of(
                        new StoredReply(9, draft, List.of(), false, Instant.parse("2026-12-05T12:00:00Z"), null)));

        assertThat(mvc.get().uri("/issues/102").exchange())
                .bodyText()
                .contains("Which Spring Boot version do you use?")
                .contains(">Needs info<")
                .contains(">Draft<")
                .contains("Sign in")
                .doesNotContain("/issues/102/replies");
    }

    @Test
    void sendsTheHomePageToTheIssues() {
        assertThat(mvc.get().uri("/").exchange()).hasStatus(HttpStatus.FOUND).hasRedirectedUrl("/issues");
    }

    static TriagedIssueDetail detail(String title, String body) { // DemoIssuePageTests uses it too
        return detail(102, title, body, DOCUMENTATION);
    }

    /** An issue the model called a BUG, with the maintainers' category {@code actual}. */
    private static TriagedIssueDetail detail(int number, Category actual) {
        return detail(number, "Startup fails after upgrade", "Body text", actual);
    }

    private static TriagedIssueDetail detail(int number, String title, String body, Category actual) {
        return new TriagedIssueDetail(
                number,
                title,
                body,
                "https://github.com/spring-projects/spring-boot/issues/" + number,
                List.of("type: documentation"),
                actual,
                List.of(new Result(
                        7,
                        BUG,
                        false,
                        0.6,
                        "The docs describe the wrong default.",
                        TriageStatus.NEEDS_REVIEW,
                        null,
                        "llama3.2",
                        "v1",
                        1,
                        CLASSIFIED)));
    }

    private static TriagedIssueDetail detailWithInvalidOutput() {
        return new TriagedIssueDetail(
                102,
                "Wrong default in the docs",
                "Body text",
                "https://github.com/spring-projects/spring-boot/issues/102",
                List.of("type: documentation"),
                DOCUMENTATION,
                List.of(new Result(
                        8,
                        null,
                        null,
                        null,
                        null,
                        TriageStatus.INVALID_OUTPUT,
                        "the answer contains no JSON object",
                        "llama3.2",
                        "v1",
                        2,
                        CLASSIFIED)));
    }
}
