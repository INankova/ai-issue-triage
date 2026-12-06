package io.github.inankova.triage.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import io.github.inankova.triage.issues.IssueState;
import io.github.inankova.triage.similarity.SimilarIssue;
import io.github.inankova.triage.similarity.SimilarIssues;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** The "Similar earlier issues" panel, which the issue page loads with htmx (ROADMAP P5.3). */
@WebMvcTest(SimilarIssuesController.class)
@Import({ViewFormats.class, SecurityConfiguration.class})
class SimilarIssuesControllerTests {

    private static final String REPO = "spring-projects/spring-boot";

    private final MockMvcTester mvc;

    @MockitoBean
    private SimilarIssues similarIssues;

    SimilarIssuesControllerTests(@Autowired MockMvcTester mvc) {
        this.mvc = mvc;
    }

    @Test
    void showsTheMostSimilarEarlierIssuesInOrderWithLinksToGitHub() {
        given(similarIssues.findSimilar(REPO, 200, SimilarIssuesController.LIMIT))
                .willReturn(List.of(
                        similar(101, "Port setting ignored", 0.912),
                        similar(102, "<script>alert('x')</script>", 0.734)));

        MvcTestResult panel = mvc.get().uri("/issues/200/similar").exchange();

        assertThat(panel).hasStatusOk().hasViewName("issues/similar :: panel");
        assertThat(panel)
                .bodyText()
                .contains("id=\"similar\"")
                .containsSubsequence("Port setting ignored", "&lt;script&gt;") // in order, and escaped
                .contains("href=\"https://github.com/spring-projects/spring-boot/issues/101\"")
                .contains("0.91")
                .contains("how close each one is, from 0 to 1") // what the number means, on the page (P8.6)
                .contains("2024-01-10")
                .doesNotContain("<script>alert")
                .doesNotContain("<html"); // a fragment, not a whole page
    }

    @Test
    void saysSoWhenThereIsNothingSimilar() {
        given(similarIssues.findSimilar(REPO, 200, SimilarIssuesController.LIMIT))
                .willReturn(List.of());

        assertThat(mvc.get().uri("/issues/200/similar").exchange()).bodyText().contains("No similar earlier issues");
    }

    private static SimilarIssue similar(int number, String title, double similarity) {
        return new SimilarIssue(
                number,
                title,
                "https://github.com/spring-projects/spring-boot/issues/" + number,
                IssueState.CLOSED,
                Instant.parse("2024-01-10T08:00:00Z"),
                similarity);
    }
}
