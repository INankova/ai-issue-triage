package io.github.inankova.triage.web;

import static io.github.inankova.triage.issues.Category.BUG;
import static io.github.inankova.triage.issues.Category.DOCUMENTATION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** The issues page and the issue detail page, with the data stubbed (ROADMAP P4.1). */
@WebMvcTest(IssuesController.class)
@Import(ViewFormats.class)
class IssuesControllerTests {

    private static final String REPO = "spring-projects/spring-boot";

    private static final Instant CLASSIFIED = Instant.parse("2026-12-01T10:05:00Z");

    private static final TriagedIssue AGREES =
            new TriagedIssue(101, "Startup fails after upgrade", BUG, BUG, 0.9, TriageStatus.NEEDS_REVIEW, CLASSIFIED);

    private static final TriagedIssue DISAGREES = new TriagedIssue(
            102, "Wrong default in the docs", BUG, DOCUMENTATION, 0.6, TriageStatus.NEEDS_REVIEW, CLASSIFIED);

    private final MockMvcTester mvc;

    @MockitoBean
    private TriageResults results;

    IssuesControllerTests(@Autowired MockMvcTester mvc) {
        this.mvc = mvc;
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
                .contains("DOCUMENTATION")
                .contains("2026-12-01 10:05 UTC")
                .contains("href=\"/issues/102\"")
                .contains("class=\"disagrees\""); // the disagreement is marked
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
                .contains("https://github.com/spring-projects/spring-boot/issues/102");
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
    void sendsTheHomePageToTheIssues() {
        assertThat(mvc.get().uri("/").exchange()).hasStatus(HttpStatus.FOUND).hasRedirectedUrl("/issues");
    }

    private static TriagedIssueDetail detail(String title, String body) {
        return new TriagedIssueDetail(
                102,
                title,
                body,
                "https://github.com/spring-projects/spring-boot/issues/102",
                List.of("type: documentation"),
                DOCUMENTATION,
                List.of(new Result(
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
}
