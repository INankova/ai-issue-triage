package io.github.inankova.triage.web;

import io.github.inankova.triage.jobs.JobAdmin;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * The jobs admin page (ROADMAP P6.2): how many background jobs of each type are in each status, and the jobs that
 * failed. A reviewer can run a dead job again, for example after starting Ollama. Only for reviewers, like everything
 * under {@code /admin} ({@link SecurityConfiguration}).
 */
@Controller
class JobsAdminController {

    /** The most failed jobs the page lists. */
    static final int FAILED_SHOWN = 50;

    private final JobAdmin jobs;

    JobsAdminController(JobAdmin jobs) {
        this.jobs = jobs;
    }

    @GetMapping("/admin/jobs")
    String jobs(Model model) {
        model.addAttribute("counts", jobs.counts());
        model.addAttribute("failed", jobs.failed(FAILED_SHOWN));
        return "admin/jobs";
    }

    /** Queues a dead job again, then shows the page again with a message (post, redirect, get). */
    @PostMapping("/admin/jobs/{id}/run-again")
    String runAgain(@PathVariable long id, RedirectAttributes redirect) {
        String message = jobs.runAgain(id)
                ? "Job " + id + " is queued again."
                : "Job " + id + " is not dead, so nothing changed.";
        redirect.addFlashAttribute("message", message);
        return "redirect:/admin/jobs";
    }
}
