package io.github.inankova.triage.triage.internal;

import static io.github.inankova.triage.issues.Category.BUG;
import static io.github.inankova.triage.issues.Category.DOCUMENTATION;
import static io.github.inankova.triage.issues.Category.QUESTION;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.inankova.triage.TestcontainersConfiguration;
import io.github.inankova.triage.issues.Category;
import io.github.inankova.triage.issues.IssueRepository;
import io.github.inankova.triage.issues.IssueSnapshot;
import io.github.inankova.triage.issues.IssueState;
import io.github.inankova.triage.issues.IssueWriter;
import io.github.inankova.triage.triage.ClassificationRef;
import io.github.inankova.triage.triage.TriageFilter;
import io.github.inankova.triage.triage.TriageOutcome;
import io.github.inankova.triage.triage.TriageOutcome.InvalidOutput;
import io.github.inankova.triage.triage.TriageOutcome.Valid;
import io.github.inankova.triage.triage.TriageResult;
import io.github.inankova.triage.triage.TriageStatus;
import io.github.inankova.triage.triage.TriagedIssue;
import io.github.inankova.triage.triage.TriagedIssueDetail;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Reading triage results back for the issues page (ROADMAP P4.1). */
@DataJpaTest
@Import({TestcontainersConfiguration.class, IssueWriter.class})
class TriageResultQueriesTests {

    private static final String REPO = "spring-projects/spring-boot";

    private final IssueWriter issueWriter;

    private final IssueRepository issues;

    private final JdbcClient jdbc;

    private final TriageResultWriter writer;

    private final TriageResultQueries queries;

    /** The ids of #101's two results: a reviewer decides on a result by its id (P4.2). */
    private long olderOf101;

    private long newestOf101;

    TriageResultQueriesTests(
            @Autowired IssueWriter issueWriter, @Autowired IssueRepository issues, @Autowired JdbcClient jdbc) {
        this.issueWriter = issueWriter;
        this.issues = issues;
        this.jdbc = jdbc;
        this.writer = new TriageResultWriter(jdbc);
        this.queries = new TriageResultQueries(jdbc);
    }

    /**
     * Four issues:
     *
     * <ul>
     *   <li>#101, labelled a bug, first classified as QUESTION, then again as BUG: the newest result counts, they agree;
     *   <li>#102, labelled documentation, classified as BUG with confidence 0.6: a disagreement that needs review;
     *   <li>#103, labelled a question, whose output stayed invalid: needs review, nothing to compare;
     *   <li>#104, never classified: not listed.
     * </ul>
     */
    @BeforeEach
    void storeIssuesAndResults() {
        store(101, "Startup fails after upgrade", List.of("type: bug"));
        store(102, "Wrong default in the docs", List.of("type: documentation"));
        store(103, "How do I set the port?", List.of("for: stackoverflow"));
        store(104, "Not classified yet", List.of("type: bug"));
        olderOf101 = save(101, valid(QUESTION, 0.7), TriageStatus.NEEDS_REVIEW, "2026-12-01T09:00:00Z");
        newestOf101 = save(101, valid(BUG, 0.9), TriageStatus.AUTO_ACCEPTED, "2026-12-01T10:00:00Z");
        save(102, valid(BUG, 0.6), TriageStatus.NEEDS_REVIEW, "2026-12-01T10:05:00Z");
        save(103, invalid(), TriageStatus.INVALID_OUTPUT, "2026-12-01T10:10:00Z");
    }

    private Valid valid(Category category, double confidence) {
        return new Valid(
                new TriageResult(category, false, confidence, "Rationale for " + category + "."),
                loggedCall(),
                "llama3.2",
                "v1",
                1);
    }

    private InvalidOutput invalid() {
        return new InvalidOutput("the answer contains no JSON object", loggedCall(), "llama3.2", "v1", 2);
    }

    /** A row in llm_call for a result to point at; its contents don't matter here. */
    private long loggedCall() {
        return jdbc.sql("""
                        INSERT INTO llm_call (purpose, provider, model, prompt_version, input_tokens, output_tokens,
                                              cost_usd, latency_ms, status, created_at)
                        VALUES ('triage', 'ollama', 'llama3.2', 'v1', 700, 50, 0, 5000, 'OK', now())
                        RETURNING id
                        """).query(Long.class).single();
    }

    @Test
    void listsTheNewestResultOfEveryClassifiedIssueNewestNumberFirst() {
        List<TriagedIssue> all = queries.list(REPO, TriageFilter.ALL);

        assertThat(all).extracting(TriagedIssue::number).containsExactly(103, 102, 101);
        TriagedIssue first = all.get(2);
        assertThat(first.title()).isEqualTo("Startup fails after upgrade");
        assertThat(first.predicted()).isEqualTo(BUG); // the second result, not the first
        assertThat(first.resultId()).isEqualTo(newestOf101);
        assertThat(first.actual()).isEqualTo(BUG);
        assertThat(first.confidence()).isEqualTo(0.9);
        assertThat(first.status()).isEqualTo(TriageStatus.AUTO_ACCEPTED);
        assertThat(first.disagrees()).isFalse();
    }

    @Test
    void showsOnlyDisagreementsWithTheMaintainersLabel() {
        List<TriagedIssue> disagreements = queries.list(REPO, TriageFilter.DISAGREEMENTS);

        assertThat(disagreements).extracting(TriagedIssue::number).containsExactly(102);
        assertThat(disagreements.getFirst().actual()).isEqualTo(DOCUMENTATION);
    }

    @Test
    void showsWhatAHumanStillHasToLookAt() {
        // NEEDS_REVIEW and INVALID_OUTPUT both wait for a human; AUTO_ACCEPTED doesn't.
        assertThat(queries.list(REPO, TriageFilter.NEEDS_REVIEW))
                .extracting(TriagedIssue::number)
                .containsExactly(103, 102);
    }

    @Test
    void findsAnIssueWithItsWholeHistoryNewestFirst() {
        TriagedIssueDetail detail = queries.find(REPO, 101).orElseThrow();

        assertThat(detail.title()).isEqualTo("Startup fails after upgrade");
        assertThat(detail.htmlUrl()).isEqualTo("https://github.com/spring-projects/spring-boot/issues/101");
        assertThat(detail.labels()).containsExactly("type: bug");
        assertThat(detail.actual()).isEqualTo(BUG);
        assertThat(detail.results()).extracting(r -> r.category()).containsExactly(BUG, QUESTION);
        assertThat(detail.results()).extracting(r -> r.id()).containsExactly(newestOf101, olderOf101);
        assertThat(detail.results().getFirst().rationale()).isEqualTo("Rationale for BUG.");
        assertThat(detail.results().getFirst().model()).isEqualTo("llama3.2");
    }

    @Test
    void findsTheErrorOfAnInvalidOutput() {
        TriagedIssueDetail detail = queries.find(REPO, 103).orElseThrow();

        assertThat(detail.results().getFirst().category()).isNull();
        assertThat(detail.results().getFirst().error()).isEqualTo("the answer contains no JSON object");
    }

    @Test
    void findsClassificationsByIdWithTheirIssueNumber() {
        // A review decision points at a classification by id; the export needs the issue number and the answer (P4.6).
        assertThat(queries.classifications(List.of(olderOf101, newestOf101, 999_999L)))
                .containsExactlyInAnyOrder(
                        new ClassificationRef(olderOf101, 101, QUESTION), new ClassificationRef(newestOf101, 101, BUG));
        assertThat(queries.classifications(List.of())).isEmpty();
    }

    @Test
    void findsNothingForAnIssueThatWasNeverClassifiedOrNeverStored() {
        assertThat(queries.find(REPO, 104)).isEmpty();
        assertThat(queries.find(REPO, 999)).isEmpty();
    }

    private void store(int number, String title, List<String> labels) {
        issueWriter.upsert(new IssueSnapshot(
                9_000_000L + number,
                REPO,
                number,
                title,
                "Body of #" + number,
                IssueState.CLOSED,
                "completed",
                labels,
                "example-user-1",
                false,
                "https://github.com/spring-projects/spring-boot/issues/" + number,
                0,
                Instant.parse("2025-03-01T00:00:00Z"),
                Instant.parse("2025-03-02T00:00:00Z"),
                Instant.parse("2025-03-02T00:00:00Z")));
    }

    private long save(int number, TriageOutcome outcome, TriageStatus status, String createdAt) {
        long issueId = issues.findByRepoAndNumber(REPO, number).orElseThrow().getId();
        return writer.save(issueId, "hash-" + number, outcome, status, Instant.parse(createdAt));
    }
}
