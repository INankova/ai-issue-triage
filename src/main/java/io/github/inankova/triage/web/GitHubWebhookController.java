package io.github.inankova.triage.web;

import io.github.inankova.triage.ingestion.GitHubWebhooks;
import io.github.inankova.triage.ingestion.WebhookOutcome;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * The URL GitHub posts webhook deliveries to (ROADMAP P6.4). Only HTTP lives here: {@link GitHubWebhooks} checks the
 * signature and queues the work, and this answers with the status that goes with its outcome.
 *
 * <p>Every header is optional and the body may be empty, so a request without them reaches the signature check and is
 * refused there with 401, instead of failing earlier with a less telling 400.
 */
@RestController
class GitHubWebhookController {

    static final String PATH = "/webhooks/github";

    private final GitHubWebhooks webhooks;

    GitHubWebhookController(GitHubWebhooks webhooks) {
        this.webhooks = webhooks;
    }

    /** The body comes as raw bytes, not parsed JSON: the signature is computed over exactly what GitHub sent. */
    @PostMapping(PATH)
    ResponseEntity<Void> receive(
            @RequestHeader(name = "X-GitHub-Event", required = false) String event,
            @RequestHeader(name = "X-GitHub-Delivery", required = false) String deliveryId,
            @RequestHeader(name = "X-Hub-Signature-256", required = false) String signature,
            @RequestBody(required = false) byte[] body) {
        WebhookOutcome outcome = webhooks.receive(event, deliveryId, signature, body == null ? new byte[0] : body);
        HttpStatus status = switch (outcome) {
            case QUEUED, DUPLICATE -> HttpStatus.ACCEPTED;
            case IGNORED -> HttpStatus.NO_CONTENT;
            case UNAUTHORIZED -> HttpStatus.UNAUTHORIZED;
            case MALFORMED -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).build();
    }
}
