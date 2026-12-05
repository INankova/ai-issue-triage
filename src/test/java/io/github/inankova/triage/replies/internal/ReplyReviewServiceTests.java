package io.github.inankova.triage.replies.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import io.github.inankova.triage.TestcontainersConfiguration;
import io.github.inankova.triage.issues.IssueSnapshot;
import io.github.inankova.triage.issues.IssueState;
import io.github.inankova.triage.issues.IssueWriter;
import io.github.inankova.triage.replies.ReplyDraft;
import io.github.inankova.triage.replies.ReplyDraft.Status;
import io.github.inankova.triage.replies.ReplyKind;
import io.github.inankova.triage.replies.ReplyReviewException;
import io.github.inankova.triage.replies.ReplyReviewException.Reason;
import io.github.inankova.triage.replies.ReplySource;
import io.github.inankova.triage.replies.StoredReply;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * The rules of a reply review (ROADMAP P7.3) on the real database: a reviewer decides on the newest draft of an issue,
 * once, and can't approve a reply to text that has changed since. Nothing is posted anywhere.
 */
@DataJpaTest
@Import({TestcontainersConfiguration.class, IssueWriter.class})
class ReplyReviewServiceTests {

    private static final String REPO = "spring-projects/spring-boot";

    private static final Instant DRAFTED = Instant.parse("2026-12-05T12:00:00Z");

    private static final Instant NOW = Instant.parse("2026-12-05T12:30:00Z");

    private final IssueWriter issueWriter;

    private final JdbcClient jdbc;

    private final ReplyDraftStore store;

    private final ReplyReviewService reviews;

    ReplyReviewServiceTests(@Autowired IssueWriter issueWriter, @Autowired JdbcClient jdbc) {
        this.issueWriter = issueWriter;
        this.jdbc = jdbc;
        this.store = new ReplyDraftStore(jdbc);
        this.reviews = new ReplyReviewService(store, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    /** #500 is the issue the drafts answer; #101 and #102 are the earlier issues the model was shown. */
    @BeforeEach
    void storeTheIssues() {
        store(500, "server.port is ignored", "server.port=9090 has no effect.");
        store(101, "SERVER_PORT wins over application.properties", "Why?");
        store(102, "Tomcat starts on 8080", "Why?");
    }

    @Test
    void showsTheNewestDraftWithItsSourcesNearestFirst() {
        save(answer());
        long newest = save(new ReplyDraft(
                500,
                Status.DRAFT,
                ReplyKind.ANSWER,
                "As explained in #102.",
                List.of(102),
                List.of(101, 102),
                null,
                null,
                "llama3.2",
                "v1",
                2));

        StoredReply reply = reviews.newest(REPO, 500).orElseThrow();

        assertThat(reply.id()).isEqualTo(newest);
        assertThat(reply.draft().body()).isEqualTo("As explained in #102.");
        assertThat(reply.draft().attempts()).isEqualTo(2);
        assertThat(reply.sources())
                .containsExactly(
                        new ReplySource(
                                101,
                                "SERVER_PORT wins over application.properties",
                                "https://github.com/spring-projects/spring-boot/issues/101",
                                false),
                        new ReplySource(
                                102,
                                "Tomcat starts on 8080",
                                "https://github.com/spring-projects/spring-boot/issues/102",
                                true));
        assertThat(reply.issueChanged()).isFalse();
        assertThat(reply.createdAt()).isEqualTo(DRAFTED);
        assertThat(reply.decidedAt()).isNull();
    }

    @Test
    void anIssueWithoutDraftsHasNone() {
        assertThat(reviews.newest(REPO, 500)).isEmpty();
        assertThat(reviews.newest(REPO, 999)).isEmpty();
    }

    @Test
    void aSourceThatIsNoLongerStoredKeepsItsNumber() {
        save(new ReplyDraft(
                500,
                Status.DRAFT,
                ReplyKind.ANSWER,
                "See #777.",
                List.of(777),
                List.of(777),
                null,
                null,
                "m",
                "v1",
                1));

        assertThat(reviews.newest(REPO, 500).orElseThrow().sources())
                .containsExactly(new ReplySource(777, null, null, true));
    }

    @Test
    void approvesTheNewestDraftOnce() {
        long id = save(answer());

        StoredReply approved = reviews.approve(REPO, 500, id);

        assertThat(approved.id()).isEqualTo(id);
        assertThat(approved.draft().status()).isEqualTo(Status.APPROVED);
        assertThat(approved.decidedAt()).isEqualTo(NOW);
        assertThat(reviews.newest(REPO, 500).orElseThrow().draft().status()).isEqualTo(Status.APPROVED);
        assertRefused(() -> reviews.approve(REPO, 500, id), Reason.ALREADY_DECIDED);
        assertRefused(() -> reviews.reject(REPO, 500, id), Reason.ALREADY_DECIDED);
    }

    @Test
    void rejectsTheNewestDraft() {
        long id = save(answer());

        StoredReply rejected = reviews.reject(REPO, 500, id);

        assertThat(rejected.draft().status()).isEqualTo(Status.REJECTED);
        assertThat(rejected.decidedAt()).isEqualTo(NOW);
        assertRefused(() -> reviews.approve(REPO, 500, id), Reason.ALREADY_DECIDED);
    }

    @Test
    void decidesOnlyOnTheNewestDraft() {
        long older = save(answer());
        save(answer());

        assertRefused(() -> reviews.approve(REPO, 500, older), Reason.NOT_THE_NEWEST);
        assertRefused(() -> reviews.reject(REPO, 500, older), Reason.NOT_THE_NEWEST);
    }

    @Test
    void refusesADraftThatIsNotThisIssues() {
        long id = save(answer());

        assertRefused(() -> reviews.approve(REPO, 500, id + 100), Reason.NO_SUCH_DRAFT);
        assertRefused(() -> reviews.approve(REPO, 101, id), Reason.NO_SUCH_DRAFT); // #101 has no drafts
        assertRefused(() -> reviews.approve(REPO, 999, id), Reason.NO_SUCH_DRAFT); // #999 isn't stored
    }

    @Test
    void anInvalidAnswerHasNothingToDecide() {
        long id = save(new ReplyDraft(
                500,
                Status.INVALID_OUTPUT,
                null,
                null,
                List.of(),
                List.of(101),
                "the answer contains no JSON object",
                null,
                "llama3.2",
                "v1",
                2));

        assertRefused(() -> reviews.approve(REPO, 500, id), Reason.NOTHING_TO_DECIDE);
        assertRefused(() -> reviews.reject(REPO, 500, id), Reason.NOTHING_TO_DECIDE);
    }

    @Test
    void aReplyToTextThatChangedCantBeApprovedButCanBeRejected() {
        long id = save(answer());
        store(500, "server.port is ignored", "server.port=9090 has no effect. Edited: it works with YAML.");

        assertThat(reviews.newest(REPO, 500).orElseThrow().issueChanged()).isTrue();
        assertRefused(() -> reviews.approve(REPO, 500, id), Reason.ISSUE_CHANGED);
        assertThat(reviews.reject(REPO, 500, id).draft().status()).isEqualTo(Status.REJECTED);
    }

    @Test
    void theDatabaseRefusesADecisionWithoutItsTime() {
        long id = save(answer());

        // The CHECK constraint of V14: APPROVED or REJECTED exactly when decided_at is set.
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> jdbc.sql("UPDATE reply_draft SET status = 'APPROVED' WHERE id = :id")
                        .param("id", id)
                        .update())
                .withMessageContaining("reply_draft_decided_at_with_decision");
    }

    private static ReplyDraft answer() {
        return new ReplyDraft(
                500,
                Status.DRAFT,
                ReplyKind.ANSWER,
                "The environment variable wins, as explained in #101.",
                List.of(101),
                List.of(101, 102),
                null,
                null,
                "llama3.2",
                "v1",
                1);
    }

    private long save(ReplyDraft draft) {
        long issueId = jdbc.sql("SELECT id FROM issue WHERE number = :number")
                .param("number", draft.number())
                .query(Long.class)
                .single();
        String contentHash = jdbc.sql("SELECT content_hash FROM issue WHERE id = :id")
                .param("id", issueId)
                .query(String.class)
                .single();
        return store.save(issueId, contentHash, draft, DRAFTED);
    }

    private void store(int number, String title, String body) {
        issueWriter.upsert(new IssueSnapshot(
                9_000_000L + number,
                REPO,
                number,
                title,
                body,
                number == 500 ? IssueState.OPEN : IssueState.CLOSED,
                null,
                List.of(),
                "example-user-1",
                false,
                "https://github.com/spring-projects/spring-boot/issues/" + number,
                0,
                Instant.parse("2026-12-01T00:00:00Z"),
                Instant.parse("2026-12-01T00:00:00Z"),
                null));
    }

    private static void assertRefused(Runnable action, Reason reason) {
        assertThatExceptionOfType(ReplyReviewException.class)
                .isThrownBy(action::run)
                .satisfies(refusal -> assertThat(refusal.reason()).isEqualTo(reason));
    }
}
