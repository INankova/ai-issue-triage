package io.github.inankova.triage.web;

import io.github.inankova.triage.issues.Category;
import io.github.inankova.triage.review.ReviewDecision;
import io.github.inankova.triage.review.ReviewException;
import io.github.inankova.triage.review.Reviews;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Accept or correct the newest classification of an issue (ROADMAP P4.2, ADR-0006). The buttons are plain HTML forms
 * that htmx enhances: htmx sends {@code HX-Request: true} and swaps in the review panel this returns, while a browser
 * without JavaScript posts the form and is redirected back to the issue page. Sign-in and CSRF protection come in P4.5.
 */
@Controller
class ReviewController {

    private final Reviews reviews;

    ReviewController(Reviews reviews) {
        this.reviews = reviews;
    }

    @PostMapping("/issues/{number}/results/{resultId}/accept")
    String accept(
            @PathVariable int number,
            @PathVariable long resultId,
            @RequestHeader(name = "HX-Request", defaultValue = "false") boolean htmx,
            Model model) {
        return answer(number, reviews.accept(IssuesController.REPO, number, resultId), htmx, model);
    }

    /** @param category one of the {@link Category} names; anything else is answered with a 400 */
    @PostMapping("/issues/{number}/results/{resultId}/correct")
    String correct(
            @PathVariable int number,
            @PathVariable long resultId,
            @RequestParam Category category,
            @RequestHeader(name = "HX-Request", defaultValue = "false") boolean htmx,
            Model model) {
        return answer(number, reviews.correct(IssuesController.REPO, number, resultId, category), htmx, model);
    }

    /** A refusal from the review rules, as a status code and a one-line reason. */
    @ExceptionHandler(ReviewException.class)
    ResponseEntity<String> refused(ReviewException refusal) {
        HttpStatus status = switch (refusal.reason()) {
            case NO_SUCH_RESULT -> HttpStatus.NOT_FOUND;
            case NOT_THE_NEWEST, ALREADY_DECIDED, NO_ANSWER_TO_ACCEPT -> HttpStatus.CONFLICT;
            case SAME_CATEGORY -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).contentType(MediaType.TEXT_PLAIN).body(refusal.getMessage());
    }

    private String answer(int number, ReviewDecision decision, boolean htmx, Model model) {
        if (!htmx) {
            return "redirect:/issues/" + number; // post/redirect/get: a reload doesn't post the form again
        }
        model.addAttribute("decision", decision);
        // The panel links the next issue in the queue, so a reviewer goes on without the list (P8.7).
        model.addAttribute("next", reviews.queue(IssuesController.REPO).next().orElse(null));
        return "issues/review :: panel";
    }
}
