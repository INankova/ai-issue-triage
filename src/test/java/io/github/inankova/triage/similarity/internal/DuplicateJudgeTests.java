package io.github.inankova.triage.similarity.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.inankova.triage.TestcontainersConfiguration;
import io.github.inankova.triage.issues.IssueRepository;
import io.github.inankova.triage.issues.IssueSnapshot;
import io.github.inankova.triage.issues.IssueState;
import io.github.inankova.triage.issues.IssueWriter;
import io.github.inankova.triage.llm.LlmGateway;
import io.github.inankova.triage.llm.LlmResponse;
import io.github.inankova.triage.similarity.DuplicateDecision;
import io.github.inankova.triage.similarity.DuplicateDecision.Status;
import io.github.inankova.triage.similarity.SimilarIssue;
import io.github.inankova.triage.similarity.SimilarIssues;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * The duplicate judge with the search and the model stubbed, and the real database for the issues' text and the stored
 * decision (ROADMAP P5.5).
 */
@DataJpaTest
@Import({TestcontainersConfiguration.class, IssueWriter.class})
class DuplicateJudgeTests {

    private static final String REPO = "spring-projects/spring-boot";

    private static final Instant NOW = Instant.parse("2026-12-04T09:00:00Z");

    private final IssueWriter issueWriter;

    private final JdbcClient jdbc;

    private final SimilarIssues similarIssues = mock(SimilarIssues.class);

    private final LlmGateway gateway = mock(LlmGateway.class);

    private final DuplicateJudge judge;

    /** The answers the stubbed model gives, one per call. */
    private final Deque<String> answers = new ArrayDeque<>();

    private long callId;

    DuplicateJudgeTests(
            @Autowired IssueWriter issueWriter, @Autowired IssueRepository issues, @Autowired JdbcClient jdbc) {
        this.issueWriter = issueWriter;
        this.jdbc = jdbc;
        this.judge = new DuplicateJudge(
                similarIssues,
                issues,
                gateway,
                new DuplicateCandidateWriter(jdbc),
                new DuplicateProperties("v1"),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    /** #500 is the new issue; #101 and #102 are its two nearest earlier issues. */
    @BeforeEach
    void storeIssues() {
        store(101, "Port setting ignored");
        store(102, "Banner shown twice");
        store(500, "server.port has no effect");
        given(similarIssues.findSimilar(REPO, 500, DuplicateJudge.CANDIDATES))
                .willReturn(List.of(similar(101, 0.9), similar(102, 0.6)));
        // A stored decision points at its llm_call row, so the stubbed calls need real rows to point at.
        callId = jdbc.sql("""
                        INSERT INTO llm_call (purpose, provider, model, prompt_version, input_tokens, output_tokens,
                                              cost_usd, latency_ms, status, created_at)
                        VALUES ('duplicate-judge', 'ollama', 'llama3.2', 'v1', 900, 40, 0, 6000, 'OK', now())
                        RETURNING id
                        """).query(Long.class).single();
        given(gateway.chat(any()))
                .willAnswer(call -> new LlmResponse(
                        callId, answers.removeFirst(), "llama3.2", 900, 40, BigDecimal.ZERO, Duration.ofSeconds(6)));
    }

    @Test
    void decidesThatTheIssueDuplicatesACandidate() {
        answers.add(
                "{\"duplicateOf\": 101, \"confidence\": 0.85, \"rationale\": \"Both say server.port is ignored.\"}");

        DuplicateDecision decision = judge.judge(REPO, 500);

        assertThat(decision.status()).isEqualTo(Status.DUPLICATE);
        assertThat(decision.duplicateOf()).isEqualTo(101);
        assertThat(decision.candidates()).containsExactly(101, 102); // nearest first, as the judge saw them
        assertThat(decision.verdict().confidence()).isEqualTo(0.85);
        assertThat(decision.attempts()).isEqualTo(1);
        assertThat(decision.promptVersion()).isEqualTo("v1");
        assertThat(storedRows()).isZero(); // judge() only decides; check() also stores
    }

    @Test
    void decidesThatTheIssueDuplicatesNone() {
        answers.add("{\"duplicateOf\": null, \"confidence\": 0.7, \"rationale\": \"Different problems.\"}");

        assertThat(judge.judge(REPO, 500).status()).isEqualTo(Status.NOT_DUPLICATE);
    }

    @Test
    void asksOnceMoreAfterAnInvalidAnswer() {
        answers.add("{\"duplicateOf\": 7, \"confidence\": 0.9, \"rationale\": \"Same.\"}"); // 7 wasn't shown
        answers.add("{\"duplicateOf\": 101, \"confidence\": 0.8, \"rationale\": \"Same.\"}");

        DuplicateDecision decision = judge.judge(REPO, 500);

        assertThat(decision.status()).isEqualTo(Status.DUPLICATE);
        assertThat(decision.attempts()).isEqualTo(2);
        verify(gateway, times(2)).chat(any());
    }

    @Test
    void givesUpAfterTwoInvalidAnswers() {
        answers.add("I think #101.");
        answers.add("Still #101.");

        DuplicateDecision decision = judge.judge(REPO, 500);

        assertThat(decision.status()).isEqualTo(Status.INVALID_OUTPUT);
        assertThat(decision.error()).contains("no JSON object");
        assertThat(decision.duplicateOf()).isNull();
    }

    @Test
    void asksNoModelWhenThereAreNoCandidates() {
        given(similarIssues.findSimilar(REPO, 101, DuplicateJudge.CANDIDATES)).willReturn(List.of());

        DuplicateDecision decision = judge.judge(REPO, 101);

        assertThat(decision.status()).isEqualTo(Status.NO_CANDIDATES);
        verifyNoInteractions(gateway);
    }

    @Test
    void checkStoresTheDecisionInDuplicateCandidate() {
        answers.add(
                "{\"duplicateOf\": 101, \"confidence\": 0.85, \"rationale\": \"Both say server.port is ignored.\"}");

        judge.check(REPO, 500);

        StoredRow row = jdbc.sql("""
                        SELECT i.number, d.status, o.number AS duplicate_of, d.candidates, d.confidence, d.rationale,
                               d.llm_call_id, d.prompt_version, d.attempts
                        FROM duplicate_candidate d
                        JOIN issue i ON i.id = d.issue_id
                        LEFT JOIN issue o ON o.id = d.duplicate_of_issue_id
                        """)
                .query((rs, n) -> new StoredRow(
                        rs.getInt("number"),
                        rs.getString("status"),
                        rs.getObject("duplicate_of", Integer.class),
                        List.of((Integer[]) rs.getArray("candidates").getArray()),
                        rs.getDouble("confidence"),
                        rs.getString("rationale"),
                        rs.getLong("llm_call_id"),
                        rs.getString("prompt_version"),
                        rs.getInt("attempts")))
                .single();
        assertThat(row)
                .isEqualTo(new StoredRow(
                        500,
                        "DUPLICATE",
                        101,
                        List.of(101, 102),
                        0.85,
                        "Both say server.port is ignored.",
                        callId,
                        "v1",
                        1));
    }

    private long storedRows() {
        return jdbc.sql("SELECT count(*) FROM duplicate_candidate")
                .query(Long.class)
                .single();
    }

    private record StoredRow(
            int number,
            String status,
            Integer duplicateOf,
            List<Integer> candidates,
            double confidence,
            String rationale,
            long callId,
            String promptVersion,
            int attempts) {}

    private static SimilarIssue similar(int number, double similarity) {
        return new SimilarIssue(
                number,
                "Issue #" + number,
                "https://github.com/spring-projects/spring-boot/issues/" + number,
                IssueState.CLOSED,
                NOW,
                similarity);
    }

    private void store(int number, String title) {
        issueWriter.upsert(new IssueSnapshot(
                9_000_000L + number,
                REPO,
                number,
                title,
                "Body of #" + number,
                IssueState.CLOSED,
                "completed",
                List.of(),
                "example-user-1",
                false,
                "https://github.com/spring-projects/spring-boot/issues/" + number,
                0,
                Instant.parse("2025-03-01T00:00:00Z"),
                Instant.parse("2025-03-02T00:00:00Z"),
                Instant.parse("2025-03-02T00:00:00Z")));
    }
}
