package io.github.inankova.triage.web;

import static io.github.inankova.triage.issues.Category.BUG;
import static io.github.inankova.triage.issues.Category.QUESTION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import io.github.inankova.triage.review.ReviewQueue;
import io.github.inankova.triage.review.Reviews;
import io.github.inankova.triage.triage.TriageStatus;
import io.github.inankova.triage.triage.TriagedIssue;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** The review queue page: what waits for a reviewer, least certain first, and counts per status (ROADMAP P4.3). */
@WebMvcTest(QueueController.class)
@Import({ViewFormats.class, SecurityConfiguration.class})
class QueueControllerTests {

    private static final String REPO = "spring-projects/spring-boot";

    private static final Instant CLASSIFIED = Instant.parse("2026-12-01T10:05:00Z");

    private final MockMvcTester mvc;

    @MockitoBean
    private Reviews reviews;

    QueueControllerTests(@Autowired MockMvcTester mvc) {
        this.mvc = mvc;
    }

    @Test
    void showsWhatWaitsInTheOrderTheQueueGivesWithCountsPerStatus() {
        given(reviews.queue(REPO))
                .willReturn(new ReviewQueue(
                        List.of(
                                new TriagedIssue(
                                        113,
                                        "Output stayed invalid",
                                        null,
                                        QUESTION,
                                        null,
                                        TriageStatus.INVALID_OUTPUT,
                                        CLASSIFIED,
                                        23),
                                new TriagedIssue(
                                        112,
                                        "Model was unsure",
                                        BUG,
                                        QUESTION,
                                        0.4,
                                        TriageStatus.NEEDS_REVIEW,
                                        CLASSIFIED,
                                        22),
                                new TriagedIssue(
                                        111,
                                        "Model was fairly sure",
                                        BUG,
                                        BUG,
                                        0.8,
                                        TriageStatus.NEEDS_REVIEW,
                                        CLASSIFIED,
                                        21)),
                        5,
                        1));

        MvcTestResult page = mvc.get().uri("/queue").exchange();

        assertThat(page).hasStatusOk().hasViewName("issues/queue");
        assertThat(page)
                .bodyText()
                .containsSubsequence("Output stayed invalid", "Model was unsure", "Model was fairly sure")
                .contains("id=\"count-needs-review\">2<")
                .contains("id=\"count-invalid-output\">1<")
                // a count that waits for a human is highlighted, but only when it isn't 0 (P8.6)
                .contains("<div class=\"count waiting\"><strong id=\"count-invalid-output\">")
                .contains("id=\"count-reviewed\">5<")
                .contains("id=\"count-auto-accepted\">1<")
                .contains("href=\"/issues/113\"");
    }

    @Test
    void saysSoWhenNothingWaits() {
        given(reviews.queue(REPO)).willReturn(new ReviewQueue(List.of(), 3, 0));

        assertThat(mvc.get().uri("/queue").exchange())
                .bodyText()
                .contains("Nothing waits for review.")
                .contains("id=\"count-reviewed\">3<")
                .contains("<div class=\"count\"><strong id=\"count-needs-review\">0<")
                .contains("<div class=\"count\"><strong id=\"count-invalid-output\">0<");
    }
}
