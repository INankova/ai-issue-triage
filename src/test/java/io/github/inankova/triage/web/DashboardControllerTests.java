package io.github.inankova.triage.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import io.github.inankova.triage.evaluation.EvalRun;
import io.github.inankova.triage.evaluation.EvalRuns;
import io.github.inankova.triage.llm.DailyUsage;
import io.github.inankova.triage.llm.LlmUsage;
import io.github.inankova.triage.review.ReviewAgreement;
import io.github.inankova.triage.review.Reviews;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** The metrics dashboard: latest eval runs, agreement from reviews, model calls and cost per day (ROADMAP P4.4). */
@WebMvcTest(DashboardController.class)
@Import({ViewFormats.class, SecurityConfiguration.class})
class DashboardControllerTests {

    private static final Instant STARTED = Instant.parse("2026-11-30T12:24:02Z");

    private final MockMvcTester mvc;

    @MockitoBean
    private EvalRuns evalRuns;

    @MockitoBean
    private Reviews reviews;

    @MockitoBean
    private LlmUsage llmUsage;

    DashboardControllerTests(@Autowired MockMvcTester mvc) {
        this.mvc = mvc;
    }

    @Test
    void showsTheLatestEvalRunsTheAgreementFromReviewsAndTheCostPerDay() {
        given(evalRuns.latest())
                .willReturn(List.of(
                        new EvalRun(
                                "classification-v1-test",
                                "LLM-v1",
                                "llama3.2",
                                300,
                                0.5023,
                                0.5633,
                                0.0,
                                0,
                                0,
                                new BigDecimal("0.00000000"),
                                STARTED),
                        new EvalRun(
                                "classification-v1-test",
                                "B1-keywords",
                                null,
                                300,
                                0.3021,
                                0.4,
                                0.0,
                                0,
                                0,
                                null,
                                STARTED)));
        given(reviews.agreement()).willReturn(new ReviewAgreement(3, 1));
        given(llmUsage.perDay(14))
                .willReturn(List.of(new DailyUsage(
                        LocalDate.parse("2026-12-01"), 245, 2, 167_193, 13_133, new BigDecimal("0.00000000"))));

        MvcTestResult page = mvc.get().uri("/dashboard").exchange();

        assertThat(page).hasStatusOk().hasViewName("dashboard");
        assertThat(page)
                .bodyText()
                // the main result in one sentence, from the first dataset's best and worst run (P8.6)
                .contains("On the 300 issues of classification-v1-test, macro-F1 runs from 0.302 (B1-keywords)"
                        + " to 0.502 (LLM-v1).")
                // the eval runs, best first as EvalRuns gives them
                .containsSubsequence("LLM-v1", "B1-keywords")
                .contains("llama3.2")
                .contains("0.502")
                .contains("56.3%")
                .contains("2026-11-30 12:24 UTC")
                // the agreement from reviews
                .contains("75%")
                .contains("3 of 4")
                // model calls and cost per day, counted back from the newest call (P8.6)
                .contains("the 14 days up to the newest one")
                .contains("2026-12-01")
                .contains("167,193")
                .contains("$0.00")
                .contains("href=\"/dashboard\""); // the header links here
    }

    @Test
    void saysSoWhenThereIsNothingToShowYet() {
        given(evalRuns.latest()).willReturn(List.of());
        given(reviews.agreement()).willReturn(new ReviewAgreement(0, 0));
        given(llmUsage.perDay(14)).willReturn(List.of());

        assertThat(mvc.get().uri("/dashboard").exchange())
                .bodyText()
                .contains("No eval runs stored yet.")
                .doesNotContain("macro-F1 runs from") // no sentence without runs
                .contains("No reviews yet.")
                .contains("No model calls logged yet.");
    }

    @Test
    void writesNoSentenceForADatasetWithOneRun() {
        // "From 0.502 to 0.502" would say nothing.
        given(evalRuns.latest())
                .willReturn(List.of(new EvalRun(
                        "classification-v1-dev-20",
                        "LLM-v1-schema",
                        "llama3.2",
                        20,
                        0.595,
                        0.65,
                        0.05,
                        0,
                        0,
                        null,
                        STARTED)));
        given(reviews.agreement()).willReturn(new ReviewAgreement(0, 0));
        given(llmUsage.perDay(14)).willReturn(List.of());

        assertThat(mvc.get().uri("/dashboard").exchange())
                .bodyText()
                .contains("0.595")
                .doesNotContain("macro-F1 runs from");
    }
}
