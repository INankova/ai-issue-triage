package io.github.inankova.triage.web;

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
 * The issues page and the issue detail page (ROADMAP P4.1, ADR-0006): server-rendered Thymeleaf views, read-only for
 * now. Review actions come in P4.2 and sign-in in P4.5.
 */
@Controller
class IssuesController {

    /** The project this deployment triages. */
    private static final String REPO = "spring-projects/spring-boot";

    private final TriageResults results;

    IssuesController(TriageResults results) {
        this.results = results;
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
        TriagedIssueDetail issue = results.find(REPO, number)
                .orElseThrow(
                        () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No classification of #" + number));
        model.addAttribute("issue", issue);
        return "issues/detail";
    }

    private static TriageFilter parse(String filter) {
        return switch (filter) {
            case "all" -> TriageFilter.ALL;
            case "disagreements" -> TriageFilter.DISAGREEMENTS;
            case "needs-review" -> TriageFilter.NEEDS_REVIEW;
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown filter: " + filter);
        };
    }
}
