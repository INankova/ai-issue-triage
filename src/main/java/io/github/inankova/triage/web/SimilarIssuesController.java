package io.github.inankova.triage.web;

import io.github.inankova.triage.similarity.SimilarIssues;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * The "Similar earlier issues" panel (ROADMAP P5.3). The issue page asks for it with htmx once it has loaded, so the
 * page doesn't wait for the search; without JavaScript, a link opens the panel on its own.
 */
@Controller
class SimilarIssuesController {

    /** How many similar issues the panel shows; the duplicate judge will look at about this many (DESIGN §9). */
    static final int LIMIT = 5;

    private final SimilarIssues similarIssues;

    SimilarIssuesController(SimilarIssues similarIssues) {
        this.similarIssues = similarIssues;
    }

    @GetMapping("/issues/{number}/similar")
    String similar(@PathVariable int number, Model model) {
        model.addAttribute("similar", similarIssues.findSimilar(IssuesController.REPO, number, LIMIT));
        return "issues/similar :: panel";
    }
}
