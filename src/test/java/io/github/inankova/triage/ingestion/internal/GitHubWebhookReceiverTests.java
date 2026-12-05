package io.github.inankova.triage.ingestion.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

import io.github.inankova.triage.ingestion.WebhookOutcome;
import io.github.inankova.triage.jobs.JobQueue;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * What a GitHub delivery turns into (ROADMAP P6.4): a SYNC_ISSUE job for an issue that changed, nothing for anything
 * else, and a refusal for a delivery without a valid signature.
 */
class GitHubWebhookReceiverTests {

    private static final String SECRET = "test-only-webhook-secret";

    private static final String DELIVERY = "72d3162e-cc78-11e3-81ab-4c9367dc0958";

    private final JobQueue queue = mock(JobQueue.class);

    private final GitHubWebhookReceiver receiver = new GitHubWebhookReceiver(queue, new WebhookProperties(SECRET));

    @Test
    void queuesASyncOfTheIssueThatChanged() {
        given(queue.enqueue(anyString(), anyString(), anyString())).willReturn(true);
        byte[] body = issuesEvent("opened", 101);

        WebhookOutcome outcome = receiver.receive("issues", DELIVERY, sign(body), body);

        assertThat(outcome).isEqualTo(WebhookOutcome.QUEUED);
        // The delivery id is the key, so a delivery GitHub sends again queues nothing new.
        then(queue)
                .should()
                .enqueue(
                        "SYNC_ISSUE",
                        "{\"repo\":\"example-user-1/sandbox\",\"number\":101}",
                        "github-delivery:" + DELIVERY);
    }

    @Test
    void recognisesADeliveryThatWasQueuedBefore() {
        given(queue.enqueue(anyString(), anyString(), anyString())).willReturn(false);
        byte[] body = issuesEvent("opened", 101);

        assertThat(receiver.receive("issues", DELIVERY, sign(body), body)).isEqualTo(WebhookOutcome.DUPLICATE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"opened", "edited", "reopened", "closed", "labeled", "unlabeled"})
    void queuesEveryActionThatChangesWhatWeStore(String action) {
        given(queue.enqueue(anyString(), anyString(), anyString())).willReturn(true);
        byte[] body = issuesEvent(action, 101);

        assertThat(receiver.receive("issues", DELIVERY, sign(body), body)).isEqualTo(WebhookOutcome.QUEUED);
    }

    @Test
    void ignoresPingsOtherEventsAndOtherActions() {
        byte[] ping = "{\"zen\":\"Keep it logically awesome.\",\"hook_id\":1}".getBytes(StandardCharsets.UTF_8);
        byte[] pullRequest = issuesEvent("opened", 102);
        byte[] assigned = issuesEvent("assigned", 101);

        assertThat(receiver.receive("ping", DELIVERY, sign(ping), ping)).isEqualTo(WebhookOutcome.IGNORED);
        assertThat(receiver.receive("pull_request", DELIVERY, sign(pullRequest), pullRequest))
                .isEqualTo(WebhookOutcome.IGNORED);
        assertThat(receiver.receive("issues", DELIVERY, sign(assigned), assigned))
                .isEqualTo(WebhookOutcome.IGNORED);
        then(queue).should(never()).enqueue(anyString(), anyString(), anyString());
    }

    @Test
    void refusesADeliveryWithoutAValidSignature() {
        byte[] body = issuesEvent("opened", 101);
        byte[] otherBody = issuesEvent("opened", 999);

        assertThat(receiver.receive("issues", DELIVERY, null, body)).isEqualTo(WebhookOutcome.UNAUTHORIZED);
        assertThat(receiver.receive("issues", DELIVERY, sign(otherBody), body)).isEqualTo(WebhookOutcome.UNAUTHORIZED);
        then(queue).should(never()).enqueue(anyString(), anyString(), anyString());
    }

    @Test
    void refusesEveryDeliveryWithoutASecret() {
        GitHubWebhookReceiver unconfigured = new GitHubWebhookReceiver(queue, new WebhookProperties(""));
        byte[] body = issuesEvent("opened", 101);

        assertThat(unconfigured.receive("issues", DELIVERY, sign(body), body)).isEqualTo(WebhookOutcome.UNAUTHORIZED);
        then(queue).should(never()).enqueue(anyString(), anyString(), anyString());
    }

    @Test
    void rejectsASignedDeliveryItCantRead() {
        byte[] notJson = "payload=%7B%7D".getBytes(StandardCharsets.UTF_8); // a webhook set to form encoding
        byte[] noIssue = "{\"action\":\"opened\",\"repository\":{\"full_name\":\"example-user-1/sandbox\"}}"
                .getBytes(StandardCharsets.UTF_8);
        byte[] badRepo = "{\"action\":\"opened\",\"issue\":{\"number\":101},\"repository\":{\"full_name\":\"../x\"}}"
                .getBytes(StandardCharsets.UTF_8);
        byte[] body = issuesEvent("opened", 101);

        assertThat(receiver.receive("issues", DELIVERY, sign(notJson), notJson)).isEqualTo(WebhookOutcome.MALFORMED);
        assertThat(receiver.receive("issues", DELIVERY, sign(noIssue), noIssue)).isEqualTo(WebhookOutcome.MALFORMED);
        assertThat(receiver.receive("issues", DELIVERY, sign(badRepo), badRepo)).isEqualTo(WebhookOutcome.MALFORMED);
        assertThat(receiver.receive("issues", null, sign(body), body)).isEqualTo(WebhookOutcome.MALFORMED);
        then(queue).should(never()).enqueue(anyString(), anyString(), anyString());
    }

    /** The parts of an {@code issues} delivery we read, among the many fields GitHub sends. */
    private static byte[] issuesEvent(String action, int number) {
        return ("""
                {
                  "action": "%s",
                  "issue": {"number": %d, "title": "Example title", "state": "open"},
                  "repository": {"full_name": "example-user-1/sandbox", "private": false},
                  "sender": {"login": "example-user-1"}
                }
                """.formatted(action, number)).getBytes(StandardCharsets.UTF_8);
    }

    private static String sign(byte[] body) {
        return "sha256=" + WebhookSignature.hmacSha256Hex(SECRET, body);
    }
}
