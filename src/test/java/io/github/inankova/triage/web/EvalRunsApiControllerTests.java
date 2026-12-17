package io.github.inankova.triage.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import io.github.inankova.triage.evaluation.EvalRun;
import io.github.inankova.triage.evaluation.EvalRuns;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** The read-only JSON API over the eval runs (ROADMAP P8.9): the dashboard's table, with the data stubbed. */
@WebMvcTest(EvalRunsApiController.class)
@Import(SecurityConfiguration.class)
class EvalRunsApiControllerTests {

    private final MockMvcTester mvc;

    @MockitoBean
    private EvalRuns evalRuns;

    EvalRunsApiControllerTests(@Autowired MockMvcTester mvc) {
        this.mvc = mvc;
    }

    @Test
    void listsTheLatestRuns() {
        // A baseline: it calls no model, so it has no model and no cost.
        given(evalRuns.latest())
                .willReturn(List.of(new EvalRun(
                        "classification-v1-test",
                        "b1",
                        null,
                        300,
                        0.502,
                        0.61,
                        0.12,
                        0,
                        0,
                        null,
                        Instant.parse("2026-12-10T08:00:00Z"))));

        MvcTestResult response = mvc.get().uri("/api/eval-runs").exchange();

        assertThat(response).hasStatusOk().hasContentType(MediaType.APPLICATION_JSON);
        assertThat(response).bodyJson().isStrictlyEqualTo("""
                [{"dataset": "classification-v1-test", "classifier": "b1", "model": null, "issues": 300,
                  "macroF1": 0.502, "accuracy": 0.61, "coverageAt95": 0.12, "invalid": 0, "failedCalls": 0,
                  "costUsd": null, "startedAt": "2026-12-10T08:00:00Z"}]
                """);
    }

    @Test
    void answersAnEmptyListBeforeAnyRun() {
        given(evalRuns.latest()).willReturn(List.of());

        assertThat(mvc.get().uri("/api/eval-runs").exchange())
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("[]");
    }
}
