package io.github.inankova.triage.web;

import io.github.inankova.triage.llm.LlmException;
import io.github.inankova.triage.replies.ReplyDrafter;
import io.github.inankova.triage.replies.ReplyReviewException;
import io.github.inankova.triage.replies.ReplyReviews;
import io.github.inankova.triage.replies.StoredReply;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Draft, approve or reject a suggested reply from the issue page (ROADMAP P7.3). Like {@link ReviewController}, the
 * buttons are plain HTML forms that htmx enhances: htmx gets back the reply panel, and a browser without JavaScript is
 * redirected back to the issue page. Approving only stores the decision; nothing is posted to GitHub.
 */
@Controller
class ReplyController {

    private static final Logger log = LoggerFactory.getLogger(ReplyController.class);

    /** What a reviewer sees when the model call fails. The details, such as host and port, go to the log only. */
    static final String DRAFT_FAILED = "The model call failed, so no reply was drafted. Try again later.";

    private final ReplyDrafter drafter;

    private final ReplyReviews replies;

    ReplyController(ReplyDrafter drafter, ReplyReviews replies) {
        this.drafter = drafter;
        this.replies = replies;
    }

    /**
     * Drafts a reply now, which takes about half a minute with the local model; the page disables the button meanwhile.
     */
    @PostMapping("/issues/{number}/replies")
    String draft(
            @PathVariable int number,
            @RequestHeader(name = "HX-Request", defaultValue = "false") boolean htmx,
            Model model,
            RedirectAttributes redirect) {
        String error = null;
        try {
            drafter.draftAndSave(IssuesController.REPO, number);
        } catch (IllegalArgumentException notStored) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, notStored.getMessage());
        } catch (LlmException failed) {
            log.warn("#{}: no reply drafted, the model call failed: {}", number, failed.getMessage());
            error = DRAFT_FAILED;
        }
        if (!htmx) {
            if (error != null) {
                // A flash attribute survives the redirect once, so the issue page can show the error.
                redirect.addFlashAttribute("replyError", error);
            }
            return "redirect:/issues/" + number;
        }
        return panel(number, replies.newest(IssuesController.REPO, number), error, model);
    }

    @PostMapping("/issues/{number}/replies/{draftId}/approve")
    String approve(
            @PathVariable int number,
            @PathVariable long draftId,
            @RequestHeader(name = "HX-Request", defaultValue = "false") boolean htmx,
            Model model) {
        return answer(number, replies.approve(IssuesController.REPO, number, draftId), htmx, model);
    }

    @PostMapping("/issues/{number}/replies/{draftId}/reject")
    String reject(
            @PathVariable int number,
            @PathVariable long draftId,
            @RequestHeader(name = "HX-Request", defaultValue = "false") boolean htmx,
            Model model) {
        return answer(number, replies.reject(IssuesController.REPO, number, draftId), htmx, model);
    }

    /** A refusal from the review rules, as a status code and a one-line reason. */
    @ExceptionHandler(ReplyReviewException.class)
    ResponseEntity<String> refused(ReplyReviewException refusal) {
        HttpStatus status = switch (refusal.reason()) {
            case NO_SUCH_DRAFT -> HttpStatus.NOT_FOUND;
            case NOT_THE_NEWEST, ALREADY_DECIDED, NOTHING_TO_DECIDE, ISSUE_CHANGED -> HttpStatus.CONFLICT;
        };
        return ResponseEntity.status(status).contentType(MediaType.TEXT_PLAIN).body(refusal.getMessage());
    }

    private static String answer(int number, StoredReply reply, boolean htmx, Model model) {
        if (!htmx) {
            return "redirect:/issues/" + number; // post/redirect/get: a reload doesn't post the form again
        }
        return panel(number, Optional.of(reply), null, model);
    }

    private static String panel(int number, Optional<StoredReply> reply, String error, Model model) {
        model.addAttribute("replyPanel", ReplyPanel.of(number, reply, error));
        return "issues/reply :: panel";
    }
}
