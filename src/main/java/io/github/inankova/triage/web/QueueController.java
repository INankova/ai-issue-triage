package io.github.inankova.triage.web;

import io.github.inankova.triage.review.Reviews;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * The review queue page (ROADMAP P4.3): what still needs a human, least certain first, with counts per status. A
 * reviewer opens an issue from here and decides on its page; a decided issue leaves the queue.
 */
@Controller
class QueueController {

    private final Reviews reviews;

    QueueController(Reviews reviews) {
        this.reviews = reviews;
    }

    @GetMapping("/queue")
    String queue(Model model) {
        model.addAttribute("queue", reviews.queue(IssuesController.REPO));
        return "issues/queue";
    }
}
