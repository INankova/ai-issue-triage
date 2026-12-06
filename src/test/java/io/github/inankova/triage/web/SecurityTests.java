package io.github.inankova.triage.web;

import static io.github.inankova.triage.issues.Category.BUG;
import static io.github.inankova.triage.issues.Category.DOCUMENTATION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;

import io.github.inankova.triage.evaluation.EvalRuns;
import io.github.inankova.triage.jobs.JobAdmin;
import io.github.inankova.triage.llm.LlmUsage;
import io.github.inankova.triage.replies.ReplyDrafter;
import io.github.inankova.triage.replies.ReplyReviews;
import io.github.inankova.triage.review.Decision;
import io.github.inankova.triage.review.ReviewAgreement;
import io.github.inankova.triage.review.ReviewDecision;
import io.github.inankova.triage.review.ReviewQueue;
import io.github.inankova.triage.review.Reviews;
import io.github.inankova.triage.similarity.SimilarIssues;
import io.github.inankova.triage.triage.TriageFilter;
import io.github.inankova.triage.triage.TriageResults;
import io.github.inankova.triage.triage.TriageStatus;
import io.github.inankova.triage.triage.TriagedIssueDetail;
import io.github.inankova.triage.triage.TriagedIssueDetail.Result;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.autoconfigure.error.BasicErrorController;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Who may do what (ROADMAP P4.5, P6.2, P7.3): anyone may read every page but the admin pages; only a signed-in
 * reviewer may see those, accept or correct, or draft, approve and reject replies, and only with the CSRF token. The reviewer's credentials come from configuration, which the environment variables
 * {@code TRIAGE_REVIEWER_USERNAME} and {@code TRIAGE_REVIEWER_PASSWORD} fill in.
 */
@WebMvcTest(
        controllers = {
            IssuesController.class,
            ReviewController.class,
            QueueController.class,
            DashboardController.class,
            LoginController.class,
            SimilarIssuesController.class,
            JobsAdminController.class,
            ReplyController.class
        })
@Import({ViewFormats.class, SecurityConfiguration.class})
@TestPropertySource(
        properties = {"triage.security.reviewer.username=alice", "triage.security.reviewer.password=test-only-password"
        })
class SecurityTests {

    private static final String REPO = "spring-projects/spring-boot";

    private static final String ACCEPT = "/issues/102/results/7/accept";

    private static final Instant WHEN = Instant.parse("2026-12-03T09:30:00Z");

    private final MockMvcTester mvc;

    @MockitoBean
    private TriageResults results;

    @MockitoBean
    private Reviews reviews;

    @MockitoBean
    private EvalRuns evalRuns;

    @MockitoBean
    private LlmUsage llmUsage;

    @MockitoBean
    private SimilarIssues similarIssues; // answers an empty list, which the panel shows as "nothing similar"

    @MockitoBean
    private JobAdmin jobs; // answers empty lists: no jobs

    @MockitoBean
    private ReplyDrafter drafter;

    @MockitoBean
    private ReplyReviews replies; // no reply draft: the panel offers to draft one

    SecurityTests(@Autowired MockMvcTester mvc) {
        this.mvc = mvc;
    }

    @BeforeEach
    void stubEveryPage() {
        given(results.list(REPO, TriageFilter.ALL)).willReturn(List.of());
        given(results.find(REPO, 102)).willReturn(Optional.of(issue102()));
        given(reviews.queue(REPO)).willReturn(new ReviewQueue(List.of(), 0, 0));
        given(reviews.agreement()).willReturn(new ReviewAgreement(0, 0));
        given(reviews.accept(REPO, 102, 7)).willReturn(new ReviewDecision(1, 7, Decision.ACCEPT, null, WHEN));
        given(evalRuns.latest()).willReturn(List.of());
        given(llmUsage.perDay(14)).willReturn(List.of());
    }

    @Test
    void anyoneCanReadEveryPage() {
        for (String page : List.of(
                "/issues",
                "/issues/102",
                "/issues/102/similar",
                "/queue",
                "/dashboard",
                "/login",
                "/css/app.css",
                "/js/htmx.min.js")) {
            assertThat(mvc.get().uri(page).exchange()).as(page).hasStatusOk();
        }
    }

    @Test
    void theAdminPagesAreForReviewersOnly() {
        // Job errors can name hosts and ports, so the admin pages are the one place anonymous visitors can't read.
        MvcTestResult page = mvc.get().uri("/admin/jobs").exchange();

        assertThat(page).hasStatus(HttpStatus.FOUND);
        assertThat(page.getResponse().getRedirectedUrl()).endsWith("/login");
        assertThat(mvc.post().uri("/admin/jobs/7/run-again").with(csrf()).exchange())
                .hasStatus(HttpStatus.FOUND);
        then(jobs).should(never()).runAgain(anyLong());
        assertThat(mvc.get().uri("/issues").exchange()).bodyText().doesNotContain("href=\"/admin/jobs\"");
    }

    /**
     * Every endpoint that can change something, found in the controllers themselves rather than listed by hand, so that
     * a new one can't be left out of the checks (P8.2). Anonymous visitors are sent to sign in, users without the role
     * are forbidden, and no request reaches a service. The expected list at the end makes a new endpoint fail this test
     * until someone looks at it. It covers the controllers this class loads; GitHub's webhook isn't one of them, as it
     * is open on purpose and checks the signature instead ({@code GitHubWebhookIntegrationTests}).
     */
    @Test
    void everyEndpointThatIsNotAGetNeedsTheReviewerRole(@Autowired RequestMappingHandlerMapping endpoints) {
        List<String> checked = new ArrayList<>();
        endpoints.getHandlerMethods().forEach((endpoint, handler) -> {
            if (handler.getBeanType() == BasicErrorController.class) {
                return; // Spring Boot's /error page, open to everyone on purpose: it shows why any request failed
            }
            Set<RequestMethod> methods = endpoint.getMethodsCondition().getMethods();
            // A mapping without a method answers every method, POST included.
            for (RequestMethod method : methods.isEmpty() ? Set.of(RequestMethod.POST) : methods) {
                if (method == RequestMethod.GET) {
                    continue;
                }
                for (String pattern : endpoint.getPatternValues()) {
                    String uri = pattern.replaceAll("\\{[^}]+}", "1"); // /issues/{number}/replies -> /issues/1/replies
                    HttpMethod http = HttpMethod.valueOf(method.name());

                    MvcTestResult anonymous =
                            mvc.method(http).uri(uri).with(csrf()).exchange();
                    assertThat(anonymous).as("anonymous " + method + " " + uri).hasStatus(HttpStatus.FOUND);
                    assertThat(anonymous.getResponse().getRedirectedUrl()).endsWith("/login");
                    assertThat(mvc.method(http)
                                    .uri(uri)
                                    .with(user("bob").roles("VIEWER"))
                                    .with(csrf())
                                    .exchange())
                            .as("viewer " + method + " " + uri)
                            .hasStatus(HttpStatus.FORBIDDEN);
                    checked.add(method + " " + pattern);
                }
            }
        });

        then(reviews).shouldHaveNoInteractions();
        then(drafter).shouldHaveNoInteractions();
        then(replies).shouldHaveNoInteractions();
        then(jobs).shouldHaveNoInteractions();
        assertThat(checked)
                .containsExactlyInAnyOrder(
                        "POST /issues/{number}/results/{resultId}/accept",
                        "POST /issues/{number}/results/{resultId}/correct",
                        "POST /issues/{number}/replies",
                        "POST /issues/{number}/replies/{draftId}/approve",
                        "POST /issues/{number}/replies/{draftId}/reject",
                        "POST /admin/jobs/{id}/run-again");
    }

    @Test
    @WithMockUser(roles = "VIEWER")
    void aSignedInUserWithoutTheReviewerRoleCantSeeTheAdminPages() {
        assertThat(mvc.get().uri("/admin/jobs").exchange()).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    @WithMockUser(roles = "REVIEWER")
    void aRunAgainWithoutTheCsrfTokenIsForbidden() {
        assertThat(mvc.post().uri("/admin/jobs/7/run-again").exchange()).hasStatus(HttpStatus.FORBIDDEN);
        then(jobs).should(never()).runAgain(anyLong());
    }

    @Test
    void anAnonymousHtmxReviewGets401AndASignInRedirectForHtmx() {
        // htmx would swap a redirected login page into the review panel, so it gets a status and HX-Redirect instead.
        MvcTestResult answer =
                mvc.post().uri(ACCEPT).with(csrf()).header("HX-Request", "true").exchange();

        assertThat(answer).hasStatus(HttpStatus.UNAUTHORIZED).hasHeader("HX-Redirect", "/login");
        then(reviews).should(never()).accept(anyString(), anyInt(), anyLong());
    }

    @Test
    void anAnonymousFormPostIsRedirectedToSignIn() {
        MvcTestResult answer = mvc.post().uri(ACCEPT).with(csrf()).exchange();

        assertThat(answer).hasStatus(HttpStatus.FOUND);
        assertThat(answer.getResponse().getRedirectedUrl()).endsWith("/login");
        then(reviews).should(never()).accept(anyString(), anyInt(), anyLong());
    }

    @Test
    @WithMockUser(roles = "REVIEWER")
    void aReviewWithoutTheCsrfTokenIsForbidden() {
        // Another site could make a signed-in reviewer's browser post this form; it can't read the token, though.
        assertThat(mvc.post().uri(ACCEPT).header("HX-Request", "true").exchange())
                .hasStatus(HttpStatus.FORBIDDEN);
        then(reviews).should(never()).accept(anyString(), anyInt(), anyLong());
    }

    @Test
    @WithMockUser(roles = "VIEWER")
    void aSignedInUserWithoutTheReviewerRoleIsForbidden() {
        assertThat(mvc.post()
                        .uri(ACCEPT)
                        .with(csrf())
                        .header("HX-Request", "true")
                        .exchange())
                .hasStatus(HttpStatus.FORBIDDEN);
        then(reviews).should(never()).accept(anyString(), anyInt(), anyLong());
    }

    @Test
    @WithMockUser(roles = "REVIEWER")
    void aReviewerWithTheCsrfTokenMayReview() {
        assertThat(mvc.post()
                        .uri(ACCEPT)
                        .with(csrf())
                        .header("HX-Request", "true")
                        .exchange())
                .hasStatusOk();
        then(reviews).should().accept(REPO, 102, 7);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/issues/102/replies", "/issues/102/replies/9/approve", "/issues/102/replies/9/reject"})
    void onlyAReviewerWithTheCsrfTokenMayDraftOrDecideOnAReply(String action) {
        // Drafting calls the model, so an anonymous visitor must not be able to start it (DESIGN §13).
        MvcTestResult anonymous = mvc.post().uri(action).with(csrf()).exchange();
        assertThat(anonymous).hasStatus(HttpStatus.FOUND);
        assertThat(anonymous.getResponse().getRedirectedUrl()).endsWith("/login");

        assertThat(mvc.post()
                        .uri(action)
                        .with(user("alice").roles("VIEWER"))
                        .with(csrf())
                        .exchange())
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.post().uri(action).with(user("alice").roles("REVIEWER")).exchange())
                .hasStatus(HttpStatus.FORBIDDEN); // no CSRF token
        then(drafter).should(never()).draftAndSave(anyString(), anyInt());
        then(replies).should(never()).approve(anyString(), anyInt(), anyLong());
        then(replies).should(never()).reject(anyString(), anyInt(), anyLong());

        assertThat(mvc.post()
                        .uri(action)
                        .with(user("alice").roles("REVIEWER"))
                        .with(csrf())
                        .exchange())
                .hasStatus(HttpStatus.FOUND) // the form post is redirected back to the issue page
                .hasRedirectedUrl("/issues/102");
    }

    @Test
    void signsInWithTheConfiguredCredentials() {
        MvcTestResult answer = mvc.post()
                .uri("/login")
                .with(csrf())
                .param("username", "alice")
                .param("password", "test-only-password")
                .exchange();

        assertThat(answer).hasStatus(HttpStatus.FOUND);
        assertThat(answer.getResponse().getRedirectedUrl()).endsWith("/queue"); // reviewers work from the queue
        assertThat(answer).matches(authenticated().withUsername("alice").withRoles("REVIEWER"));
    }

    @Test
    void refusesAWrongPassword() {
        MvcTestResult answer = mvc.post()
                .uri("/login")
                .with(csrf())
                .param("username", "alice")
                .param("password", "not-the-password")
                .exchange();

        assertThat(answer.getResponse().getRedirectedUrl()).endsWith("/login?error");
        assertThat(answer).matches(unauthenticated());
        assertThat(mvc.get().uri("/login?error").exchange()).bodyText().contains("Wrong username or password.");
    }

    @Test
    @WithMockUser(username = "alice", roles = "REVIEWER")
    void signsOut() {
        MvcTestResult answer = mvc.post().uri("/logout").with(csrf()).exchange();

        assertThat(answer).hasStatus(HttpStatus.FOUND);
        assertThat(answer.getResponse().getRedirectedUrl()).endsWith("/issues");
        assertThat(answer).matches(unauthenticated());
    }

    private static TriagedIssueDetail issue102() {
        return new TriagedIssueDetail(
                102,
                "Wrong default in the docs",
                "Body text",
                "https://github.com/spring-projects/spring-boot/issues/102",
                List.of("type: documentation"),
                DOCUMENTATION,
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
                        WHEN)));
    }
}
