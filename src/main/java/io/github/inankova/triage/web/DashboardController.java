package io.github.inankova.triage.web;

import io.github.inankova.triage.evaluation.EvalRuns;
import io.github.inankova.triage.llm.LlmUsage;
import io.github.inankova.triage.review.Reviews;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * The metrics dashboard (ROADMAP P4.4): the latest eval runs, how often reviewers agreed with the model, and what the
 * model calls cost per day. Each number comes from the module that owns it; this controller only puts them on a page.
 */
@Controller
class DashboardController {

    /** How many days of model calls the page shows. */
    private static final int DAYS = 14;

    private final EvalRuns evalRuns;

    private final Reviews reviews;

    private final LlmUsage llmUsage;

    DashboardController(EvalRuns evalRuns, Reviews reviews, LlmUsage llmUsage) {
        this.evalRuns = evalRuns;
        this.reviews = reviews;
        this.llmUsage = llmUsage;
    }

    @GetMapping("/dashboard")
    String dashboard(Model model) {
        model.addAttribute("runs", evalRuns.latest());
        model.addAttribute("agreement", reviews.agreement());
        model.addAttribute("days", llmUsage.perDay(DAYS));
        model.addAttribute("period", DAYS);
        return "dashboard";
    }
}
