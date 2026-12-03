package io.github.inankova.triage.review.internal;

import static io.github.inankova.triage.issues.Category.DOCUMENTATION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.inankova.triage.TestcontainersConfiguration;
import io.github.inankova.triage.issues.IssueSnapshot;
import io.github.inankova.triage.issues.IssueState;
import io.github.inankova.triage.issues.IssueWriter;
import io.github.inankova.triage.review.Decision;
import io.github.inankova.triage.review.ReviewAgreement;
import io.github.inankova.triage.review.ReviewDecision;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Saving and reading review decisions in {@code review_decision} (migration V7, ROADMAP P4.2). */
@DataJpaTest
@Import({TestcontainersConfiguration.class, IssueWriter.class})
class ReviewDecisionStoreTests {

    private static final String REPO = "spring-projects/spring-boot";

    private static final Instant DECIDED = Instant.parse("2026-12-03T09:30:00Z");

    private final IssueWriter issueWriter;

    private final JdbcClient jdbc;

    private final ReviewDecisionStore store;

    /** The classification every test decides on. */
    private long resultId;

    ReviewDecisionStoreTests(@Autowired IssueWriter issueWriter, @Autowired JdbcClient jdbc) {
        this.issueWriter = issueWriter;
        this.jdbc = jdbc;
        this.store = new ReviewDecisionStore(jdbc);
    }

    /** Issue #102, classified once as BUG; a decision needs a row in triage_result to point at. */
    @BeforeEach
    void storeAClassifiedIssue() {
        issueWriter.upsert(new IssueSnapshot(
                9_000_102L,
                REPO,
                102,
                "Wrong default in the docs",
                "Body of #102",
                IssueState.CLOSED,
                "completed",
                List.of("type: documentation"),
                "example-user-1",
                false,
                "https://github.com/spring-projects/spring-boot/issues/102",
                0,
                Instant.parse("2025-03-01T00:00:00Z"),
                Instant.parse("2025-03-02T00:00:00Z"),
                Instant.parse("2025-03-02T00:00:00Z")));
        resultId = anotherClassification();
    }

    /** One more classification of #102, as BUG; each one can get a decision of its own. */
    private long anotherClassification() {
        long issueId = jdbc.sql("SELECT id FROM issue WHERE repo = :repo AND number = 102")
                .param("repo", REPO)
                .query(Long.class)
                .single();
        long callId = jdbc.sql("""
                        INSERT INTO llm_call (purpose, provider, model, prompt_version, input_tokens, output_tokens,
                                              cost_usd, latency_ms, status, created_at)
                        VALUES ('triage', 'ollama', 'llama3.2', 'v1', 700, 50, 0, 5000, 'OK', now())
                        RETURNING id
                        """).query(Long.class).single();
        return jdbc.sql("""
                        INSERT INTO triage_result (issue_id, llm_call_id, prompt_version, model, category,
                                                   is_regression, confidence, rationale, status, attempts, created_at)
                        VALUES (:issueId, :callId, 'v1', 'llama3.2', 'BUG',
                                false, 0.6, 'Looks like a bug.', 'NEEDS_REVIEW', 1, now())
                        RETURNING id
                        """)
                .param("issueId", issueId)
                .param("callId", callId)
                .query(Long.class)
                .single();
    }

    @Test
    void savesAnAcceptance() {
        ReviewDecision saved =
                store.save(resultId, Decision.ACCEPT, null, DECIDED).orElseThrow();

        assertThat(saved.id()).isPositive();
        assertThat(saved.triageResultId()).isEqualTo(resultId);
        assertThat(saved.decision()).isEqualTo(Decision.ACCEPT);
        assertThat(saved.correctedCategory()).isNull();
        assertThat(saved.decidedAt()).isEqualTo(DECIDED);
        assertThat(store.find(resultId)).contains(saved);
    }

    @Test
    void savesACorrectionWithTheRightCategory() {
        ReviewDecision saved =
                store.save(resultId, Decision.CORRECT, DOCUMENTATION, DECIDED).orElseThrow();

        assertThat(saved.decision()).isEqualTo(Decision.CORRECT);
        assertThat(saved.correctedCategory()).isEqualTo(DOCUMENTATION);
        assertThat(store.find(resultId)).contains(saved);
    }

    @Test
    void keepsTheFirstDecisionWhenASecondOneComes() {
        // For example a double click, or a second browser tab: one classification gets one decision.
        ReviewDecision first =
                store.save(resultId, Decision.ACCEPT, null, DECIDED).orElseThrow();

        assertThat(store.save(resultId, Decision.CORRECT, DOCUMENTATION, DECIDED.plusSeconds(5)))
                .isEmpty();
        assertThat(store.find(resultId)).contains(first);
    }

    @Test
    void findsNothingForAClassificationNobodyDecidedOn() {
        assertThat(store.find(resultId)).isEmpty();
    }

    @Test
    void tellsWhichOfTheGivenClassificationsWereDecided() {
        store.save(resultId, Decision.ACCEPT, null, DECIDED);

        assertThat(store.decided(List.of(resultId, resultId + 1000))).containsExactly(resultId);
    }

    @Test
    void findsNoDecisionsAmongNoClassifications() {
        // "IN ()" isn't valid SQL, so an empty list must not reach the database.
        assertThat(store.decided(List.of())).isEmpty();
    }

    @Test
    void findsEveryDecisionInTheOrderTheyWereMade() {
        long second = anotherClassification();
        ReviewDecision first =
                store.save(resultId, Decision.ACCEPT, null, DECIDED).orElseThrow();
        ReviewDecision then = store.save(second, Decision.CORRECT, DOCUMENTATION, DECIDED.plusSeconds(60))
                .orElseThrow();

        assertThat(store.findAll()).containsExactly(first, then);
    }

    @Test
    void countsAcceptedAndCorrectedDecisions() {
        assertThat(store.agreement()).isEqualTo(new ReviewAgreement(0, 0));

        store.save(resultId, Decision.ACCEPT, null, DECIDED);
        store.save(anotherClassification(), Decision.CORRECT, DOCUMENTATION, DECIDED);
        store.save(anotherClassification(), Decision.ACCEPT, null, DECIDED);

        assertThat(store.agreement()).isEqualTo(new ReviewAgreement(2, 1));
    }

    @Test
    void theDatabaseRefusesACorrectionWithoutACategory() {
        assertThatThrownBy(() -> store.save(resultId, Decision.CORRECT, null, DECIDED))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void theDatabaseRefusesAnAcceptanceThatNamesACategory() {
        assertThatThrownBy(() -> store.save(resultId, Decision.ACCEPT, DOCUMENTATION, DECIDED))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
