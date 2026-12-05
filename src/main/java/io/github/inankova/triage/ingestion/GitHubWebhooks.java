package io.github.inankova.triage.ingestion;

/**
 * Receives GitHub webhook deliveries (DESIGN §12, ROADMAP P6.4). A delivery is only a signal that an issue changed:
 * it queues a job that reads the issue from GitHub again, and the endpoint answers at once.
 */
public interface GitHubWebhooks {

    /**
     * Checks the signature, then queues a sync of the issue for an {@code issues} event that changes what we store.
     *
     * @param event the {@code X-GitHub-Event} header, such as {@code issues} or {@code ping}; may be null
     * @param deliveryId the {@code X-GitHub-Delivery} header, unique per delivery; may be null
     * @param signature the {@code X-Hub-Signature-256} header; may be null
     * @param body the request body exactly as received, since the signature is computed over these bytes
     */
    WebhookOutcome receive(String event, String deliveryId, String signature, byte[] body);
}
