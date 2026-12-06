package io.github.inankova.triage.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import io.github.inankova.triage.evaluation.EvalRuns;
import io.github.inankova.triage.llm.LlmUsage;
import io.github.inankova.triage.review.ReviewAgreement;
import io.github.inankova.triage.review.Reviews;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/**
 * Pages of the read-only demo that used to ask a visitor for something the demo can't do (ROADMAP P8.6): to review
 * issues, and to sign in. Nobody can sign in to the demo, so they say that instead.
 */
@WebMvcTest(
        controllers = {DashboardController.class, LoginController.class},
        properties = "triage.demo.enabled=true")
@Import({ViewFormats.class, SecurityConfiguration.class})
class DemoDeadEndsTests {

    private final MockMvcTester mvc;

    @MockitoBean
    private EvalRuns evalRuns;

    @MockitoBean
    private Reviews reviews;

    @MockitoBean
    private LlmUsage llmUsage;

    DemoDeadEndsTests(@Autowired MockMvcTester mvc) {
        this.mvc = mvc;
    }

    @Test
    void theDashboardSaysReviewingIsOffInsteadOfAskingForReviews() {
        given(evalRuns.latest()).willReturn(List.of());
        given(reviews.agreement()).willReturn(new ReviewAgreement(0, 0));
        given(llmUsage.perDay(14)).willReturn(List.of());

        assertThat(mvc.get().uri("/dashboard").exchange())
                .bodyText()
                .contains("No reviews: reviewing is off in this read-only demo.")
                .doesNotContain("Accept or correct issues");
    }

    @Test
    void theSignInPageSaysSigningInIsOffInsteadOfShowingTheForm() {
        assertThat(mvc.get().uri("/login").exchange())
                .hasStatusOk()
                .bodyText()
                .contains("Signing in is off in this read-only demo")
                .doesNotContain("name=\"password\"");
    }
}
