package io.github.inankova.triage.web;

import io.github.inankova.triage.ingestion.GitHubWebhooks;
import io.github.inankova.triage.ingestion.WebhookOutcome;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "Webhook", description = "Where GitHub sends issue events")
class GitHubWebhookController {

    static final String PATH = "/webhooks/github";

    private final GitHubWebhooks webhooks;

    GitHubWebhookController(GitHubWebhooks webhooks) {
        this.webhooks = webhooks;
    }

    /** The body comes as raw bytes, not parsed JSON: the signature is computed over exactly what GitHub sent. */
    @PostMapping(PATH)
    @Operation(
            summary = "Receive a GitHub webhook delivery",
            description = "GitHub signs each delivery with the shared secret, TRIAGE_WEBHOOK_SECRET. A changed issue is"
                    + " queued for a sync; nothing else happens until that job runs.",
            requestBody =
                    @io.swagger.v3.oas.annotations.parameters.RequestBody(
                            description = "The event as GitHub sends it",
                            content = @Content(mediaType = "application/json", schema = @Schema(type = "object"))))
    @ApiResponse(responseCode = "202", description = "A sync of the issue was queued, now or by an earlier delivery")
    @ApiResponse(responseCode = "204", description = "A valid delivery the app doesn't act on, such as ping")
    @ApiResponse(responseCode = "400", description = "Signed, but without a delivery id or the fields the app reads")
    @ApiResponse(responseCode = "401", description = "No secret is set, or the signature is missing or wrong")
    ResponseEntity<Void> receive(
            @Parameter(description = "The event, such as issues or ping")
                    @RequestHeader(name = "X-GitHub-Event", required = false)
                    String event,
            @Parameter(description = "GitHub's id of the delivery, so a repeat queues nothing new")
                    @RequestHeader(name = "X-GitHub-Delivery", required = false)
                    String deliveryId,
            @Parameter(description = "sha256= and the body's HMAC-SHA256 with the shared secret, in hex")
                    @RequestHeader(name = "X-Hub-Signature-256", required = false)
                    String signature,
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
