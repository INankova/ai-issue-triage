package io.github.inankova.triage.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import io.github.inankova.triage.replies.ReplyReviews;
import io.github.inankova.triage.review.Reviews;
import io.github.inankova.triage.triage.TriageResults;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/**
 * The issue page in the read-only demo (ROADMAP P8.4): nobody can sign in there, so the review and reply panels say
 * that reviewing is off instead of asking the visitor to sign in. IssuesControllerTests covers the same page outside
 * the demo.
 */
@WebMvcTest(controllers = IssuesController.class, properties = "triage.demo.enabled=true")
@Import({ViewFormats.class, SecurityConfiguration.class})
class DemoIssuePageTests {

    private final MockMvcTester mvc;

    @MockitoBean
    private TriageResults results;

    @MockitoBean
    private Reviews reviews; // no decision: Mockito answers an empty Optional

    @MockitoBean
    private ReplyReviews replies; // no reply draft

    DemoIssuePageTests(@Autowired MockMvcTester mvc) {
        this.mvc = mvc;
    }

    @Test
    void saysReviewingIsOffInsteadOfAskingTheVisitorToSignIn() {
        given(results.find("spring-projects/spring-boot", 102))
                .willReturn(Optional.of(IssuesControllerTests.detail("Wrong default in the docs", "Body text")));

        assertThat(mvc.get().uri("/issues/102").exchange())
                .bodyText()
                .contains("Reviewing is off in this read-only demo.")
                .contains("Drafting and reviewing replies is off in this read-only demo.")
                .doesNotContain("as a reviewer")
                .doesNotContain("href=\"/login\"")
                .doesNotContain("hx-post");
    }

    @Test
    void showsNoFormAnywhereInTheDemo() {
        // The tabs on the issue page are radio inputs, but outside any form (P8.7): the demo still has nothing to send.
        given(results.find("spring-projects/spring-boot", 102))
                .willReturn(Optional.of(IssuesControllerTests.detail("Wrong default in the docs", "Body text")));

        assertThat(mvc.get().uri("/issues/102").exchange())
                .bodyText()
                .doesNotContain("<form")
                .doesNotContain("href=\"/login\"")
                .contains("Reviewing is off in this read-only demo.")
                .contains("Drafting and reviewing replies is off in this read-only demo.");
    }
}
