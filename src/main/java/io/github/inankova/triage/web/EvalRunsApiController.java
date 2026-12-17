package io.github.inankova.triage.web;

import io.github.inankova.triage.evaluation.EvalRun;
import io.github.inankova.triage.evaluation.EvalRuns;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The read-only JSON API over the eval runs (ROADMAP P8.9): the table on the dashboard. {@link EvalRun} holds only
 * headline numbers, so it goes out as it is.
 */
@RestController
@Tag(name = "Eval runs", description = "How well each classifier did, as the dashboard shows it")
class EvalRunsApiController {

    private final EvalRuns evalRuns;

    EvalRunsApiController(EvalRuns evalRuns) {
        this.evalRuns = evalRuns;
    }

    /** The newest run of each classifier and model on each dataset, the test split first. */
    @GetMapping(path = "/api/eval-runs", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            summary = "List the latest eval runs",
            description = "The newest run of each classifier and model on each dataset, the test split first. A"
                    + " baseline calls no model, so its model and cost are null.")
    List<EvalRun> latest() {
        return evalRuns.latest();
    }
}
