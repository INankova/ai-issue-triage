package io.github.inankova.triage.ingestion.internal;

import io.github.inankova.triage.ingestion.GitHubWebhooks;
import io.github.inankova.triage.ingestion.WebhookOutcome;
import io.github.inankova.triage.jobs.JobQueue;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * The {@link GitHubWebhooks} the endpoint calls (ROADMAP P6.4). It answers in milliseconds: the GitHub call and the
 * upsert happen later, in {@link SyncIssueJob}. GitHub counts a delivery as failed if the answer takes over 10 seconds.
 */
@Component
class GitHubWebhookReceiver implements GitHubWebhooks {

    private static final Logger log = LoggerFactory.getLogger(GitHubWebhookReceiver.class);

    /** The actions that change what we store; others, such as {@code assigned} or {@code pinned}, don't. */
    private static final Set<String> SYNCED_ACTIONS =
            Set.of("opened", "edited", "reopened", "closed", "labeled", "unlabeled");

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final JobQueue queue;

    private final WebhookProperties properties;

    GitHubWebhookReceiver(JobQueue queue, WebhookProperties properties) {
        this.queue = queue;
        this.properties = properties;
    }

    @Override
    public WebhookOutcome receive(String event, String deliveryId, String signature, byte[] body) {
        // The signature first: until it is checked, nothing in the request can be trusted, not even for a log line.
        if (!WebhookSignature.isValid(properties.secret(), body, signature)) {
            log.warn(
                    properties.hasSecret()
                            ? "Refused a webhook delivery without a valid signature"
                            : "Refused a webhook delivery: TRIAGE_WEBHOOK_SECRET isn't set");
            return WebhookOutcome.UNAUTHORIZED;
        }
        if (deliveryId == null || deliveryId.isBlank()) {
            return WebhookOutcome.MALFORMED;
        }
        if (!"issues".equals(event)) {
            log.info("Webhook delivery {}: ignored the {} event", deliveryId, event);
            return WebhookOutcome.IGNORED;
        }
        GitHubIssuesEvent payload;
        try {
            payload = JSON.readValue(body, GitHubIssuesEvent.class);
        } catch (JacksonException e) {
            return WebhookOutcome.MALFORMED; // such as a webhook set to send form data instead of JSON
        }
        if (payload == null || !SYNCED_ACTIONS.contains(payload.action())) {
            log.info(
                    "Webhook delivery {}: ignored the issues action {}",
                    deliveryId,
                    payload == null ? null : payload.action());
            return WebhookOutcome.IGNORED;
        }
        if (payload.issue() == null
                || payload.issue().number() <= 0
                || payload.repository() == null
                || !GitHubClient.isRepository(payload.repository().fullName())) {
            return WebhookOutcome.MALFORMED;
        }
        String repo = payload.repository().fullName();
        int number = payload.issue().number();
        // The delivery id is the idempotency key: GitHub sends a delivery again when it saw no answer, and the second
        // one finds the key taken and queues nothing.
        boolean queued = queue.enqueue(
                SyncIssueJob.TYPE, new SyncIssuePayload(repo, number).toJson(), "github-delivery:" + deliveryId);
        log.info(
                "Webhook delivery {}: {} #{} {}, {}",
                deliveryId,
                repo,
                number,
                payload.action(),
                queued ? "sync queued" : "queued before");
        return queued ? WebhookOutcome.QUEUED : WebhookOutcome.DUPLICATE;
    }
}
