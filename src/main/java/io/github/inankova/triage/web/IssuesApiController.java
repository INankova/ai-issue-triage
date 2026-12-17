package io.github.inankova.triage.web;

import io.github.inankova.triage.review.ReviewDecision;
import io.github.inankova.triage.review.Reviews;
import io.github.inankova.triage.triage.TriageResults;
import io.github.inankova.triage.triage.TriagedIssueDetail;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * The read-only JSON API over the classified issues (ROADMAP P8.9). It returns what the issues page and the issue
 * detail page show, from the same queries, and writes nothing: accepting or correcting a label stays on the pages.
 */
@RestController
// JSON only; an error still answers as application/problem+json.
@RequestMapping(path = "/api/issues", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Issues", description = "The classified issues, as the issues page and the issue page show them")
class IssuesApiController {

    private final TriageResults results;

    private final Reviews reviews;

    IssuesApiController(TriageResults results, Reviews reviews) {
        this.results = results;
        this.reviews = reviews;
    }

    /** @param filter {@code all}, {@code disagreements} or {@code needs-review}, as on the issues page */
    @GetMapping
    @Operation(
            summary = "List the classified issues",
            description = "The newest classification of every classified issue, highest issue number first.")
    @ApiResponse(responseCode = "200", description = "The issues; an empty list before any is classified")
    @ApiResponse(
            responseCode = "400",
            description = "An unknown filter",
            content =
                    @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ProblemDetail.class)))
    List<IssueSummaryResponse> list(
            @Parameter(
                            description = "All issues, the ones where the model and the maintainers chose different"
                                    + " categories, or the ones a reviewer still has to look at",
                            schema = @Schema(allowableValues = {"all", "disagreements", "needs-review"}))
                    @RequestParam(defaultValue = "all")
                    String filter) {
        return results.list(IssuesController.REPO, IssuesController.parse(filter)).stream()
                .map(IssueSummaryResponse::of)
                .toList();
    }

    @GetMapping("/{number}")
    @Operation(
            summary = "Get one issue",
            description = "Every classification the issue got, newest first, and the review decision on the newest.")
    @ApiResponse(responseCode = "200", description = "The issue")
    @ApiResponse(
            responseCode = "404",
            description = "The issue was never classified",
            content =
                    @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ProblemDetail.class)))
    IssueDetailResponse detail(
            @Parameter(description = "The issue's number on GitHub", example = "52924") @PathVariable int number) {
        TriagedIssueDetail issue = results.find(IssuesController.REPO, number)
                .orElseThrow(
                        () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No classification of #" + number));
        ReviewDecision decision = reviews.decisionFor(issue.latest().id()).orElse(null);
        return IssueDetailResponse.of(issue, decision);
    }
}
