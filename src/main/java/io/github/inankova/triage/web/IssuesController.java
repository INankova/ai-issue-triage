package io.github.inankova.triage.web;

import io.github.inankova.triage.issues.Category;
import io.github.inankova.triage.replies.ReplyReviews;
import io.github.inankova.triage.review.ReviewDecision;
import io.github.inankova.triage.review.Reviews;
import io.github.inankova.triage.triage.TriageFilter;
import io.github.inankova.triage.triage.TriageResults;
import io.github.inankova.triage.triage.TriagedIssueDetail;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

/**
 * The issues page and the issue detail page (ROADMAP P4.1, ADR-0006): server-rendered Thymeleaf views. The detail page
 * includes the review panel, whose actions {@link ReviewController} handles (P4.2), and the reply panel, whose actions
 * {@link ReplyController} handles (P7.3).
 */
@Controller
class IssuesController {

    /** The project this deployment triages. */
    static final String REPO = "spring-projects/spring-boot";

    private final TriageResults results;

    private final Reviews reviews;

    private final ReplyReviews replies;

    IssuesController(TriageResults results, Reviews reviews, ReplyReviews replies) {
        this.results = results;
        this.reviews = reviews;
        this.replies = replies;
    }

    @GetMapping("/")
    String home() {
        return "redirect:/issues";
    }

    /** @param filter {@code all}, {@code disagreements} or {@code needs-review}, as the filter links write it */
    @GetMapping("/issues")
    String list(@RequestParam(defaultValue = "all") String filter, Model model) {
        model.addAttribute("issues", results.list(REPO, parse(filter)));
        model.addAttribute("filter", filter);
        return "issues/list";
    }

    @GetMapping("/issues/{number}")
    String detail(@PathVariable int number, Model model) {
        // Set by ReplyController as a flash attribute when drafting failed without JavaScript. Spring puts flash
        // attributes in the model; reading it from there, not from a request parameter, keeps the URL from setting it.
        String replyError = (String) model.getAttribute("replyError");
        TriagedIssueDetail issue = results.find(REPO, number)
                .orElseThrow(
                        () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No classification of #" + number));
        model.addAttribute("issue", issue);
        // The review panel: the decision on the newest classification, or the forms while there is none.
        ReviewDecision decision = reviews.decisionFor(issue.latest().id()).orElse(null);
        model.addAttribute("decision", decision);
        if (decision != null) {
            // Once decided, the panel links the next issue in the queue (P8.7), as it does right after the decision.
            model.addAttribute("next", reviews.queue(REPO).next().orElse(null));
        }
        model.addAttribute("categories", Category.values());
        // The reply panel (P7.3): the newest reply draft, or the offer to draft one.
        model.addAttribute("replyPanel", ReplyPanel.of(number, replies.newest(REPO, number), replyError));
        return "issues/detail";
    }

    /** Also used by {@link IssuesApiController}, so the page and the API accept the same filters (P8.9). */
    static TriageFilter parse(String filter) {
        return switch (filter) {
            case "all" -> TriageFilter.ALL;
            case "disagreements" -> TriageFilter.DISAGREEMENTS;
            case "needs-review" -> TriageFilter.NEEDS_REVIEW;
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown filter: " + filter);
        };
    }
}
