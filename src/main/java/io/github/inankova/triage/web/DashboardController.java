package io.github.inankova.triage.web;

import io.github.inankova.triage.evaluation.EvalRun;
import io.github.inankova.triage.evaluation.EvalRuns;
import io.github.inankova.triage.llm.LlmUsage;
import io.github.inankova.triage.review.Reviews;
import java.util.List;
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
        List<EvalRun> runs = evalRuns.latest();
        model.addAttribute("runs", runs);
        // The sentence above the table compares the best and the worst run on the first dataset (P8.6). With one run
        // there is nothing to compare, so there is no sentence.
        List<EvalRun> firstDataset = firstDataset(runs);
        if (firstDataset.size() > 1) {
            model.addAttribute("best", firstDataset.getFirst());
            model.addAttribute("worst", firstDataset.getLast());
        }
        model.addAttribute("agreement", reviews.agreement());
        model.addAttribute("days", llmUsage.perDay(DAYS));
        model.addAttribute("period", DAYS);
        return "dashboard";
    }

    /**
     * The runs on the first dataset. EvalRuns lists the test split first and, within a dataset, the best run first, so
     * the first of them is the best and the last the worst.
     */
    private static List<EvalRun> firstDataset(List<EvalRun> runs) {
        if (runs.isEmpty()) {
            return List.of();
        }
        String dataset = runs.getFirst().dataset();
        return runs.stream().filter(run -> run.dataset().equals(dataset)).toList();
    }
}
