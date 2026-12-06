package io.github.inankova.triage.replies.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import io.github.inankova.triage.TestcontainersConfiguration;
import io.github.inankova.triage.issues.IssueSnapshot;
import io.github.inankova.triage.issues.IssueState;
import io.github.inankova.triage.issues.IssueWriter;
import io.github.inankova.triage.replies.KnowledgeSource;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.StringJoiner;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.transaction.BeforeTransaction;

/**
 * Searching the knowledge base (ROADMAP P7.1): the closed issues nearest to a new one, by the embeddings that P5 made,
 * but only those with a maintainer answer.
 *
 * <p>The vectors use only their first two of 384 numbers, so the cosine similarities are easy to work out: {@code [1,
 * 0.1]} against {@code [1, 0]} is 1 / √1.01 ≈ 0.995.
 */
@DataJpaTest
@Import({TestcontainersConfiguration.class, IssueWriter.class})
class KnowledgeBaseSearchTests {

    private static final String REPO = "spring-projects/spring-boot";

    private static final Instant NOW = Instant.parse("2026-12-05T12:00:00Z");

    private static final int DIMENSIONS = 384;

    private final IssueWriter issueWriter;

    private final JdbcClient jdbc;

    private final KnowledgeSourceStore store;

    private final KnowledgeBaseSearch search;

    KnowledgeBaseSearchTests(@Autowired IssueWriter issueWriter, @Autowired JdbcClient jdbc) {
        this.issueWriter = issueWriter;
        this.jdbc = jdbc;
        this.store = new KnowledgeSourceStore(jdbc);
        this.search = new KnowledgeBaseSearch(jdbc);
    }

    /** Clears away the rows earlier tests rolled back, or the index can miss rows (DESIGN §16). */
    @BeforeTransaction
    void removeRowsThatEarlierTestsRolledBack() {
        jdbc.sql("VACUUM issue_embedding").update();
    }

    @Test
    void findsTheNearestIssuesThatMaintainersAnswered() {
        issue(200, REPO, IssueState.OPEN, vector(1, 0));
        store.save(issue(101, REPO, IssueState.CLOSED, vector(1, 0.1f)), "Use the property.", NOW);
        store.save(issue(102, REPO, IssueState.CLOSED, vector(1, 0.5f)), "This is expected.", NOW);
        store.save(issue(103, REPO, IssueState.CLOSED, vector(1, 0.05f)), null, NOW); // checked, no answer
        issue(104, REPO, IssueState.CLOSED, vector(1, 0.01f)); // not checked yet
        // Answered, then reopened: the answer didn't solve it.
        store.save(issue(105, REPO, IssueState.OPEN, vector(1, 0.02f)), "Fixed.", NOW);
        // The same vector in another repository, whose numbers and links mean nothing here.
        store.save(issue(106, "example-user-1/sandbox", IssueState.CLOSED, vector(1, 0)), "Elsewhere.", NOW);

        List<KnowledgeSource> sources = search.findSources(REPO, 200, 5);

        assertThat(sources).extracting(KnowledgeSource::number).containsExactly(101, 102);
        KnowledgeSource nearest = sources.getFirst();
        assertThat(nearest.title()).isEqualTo("Issue #101");
        assertThat(nearest.htmlUrl()).isEqualTo("https://github.com/spring-projects/spring-boot/issues/101");
        assertThat(nearest.answer()).isEqualTo("Use the property.");
        assertThat(nearest.similarity()).isCloseTo(0.995, within(0.001));
    }

    @Test
    void neverFindsTheIssueItself() {
        // A closed issue can be a source and the issue a reply is drafted for at once, for example in an eval.
        store.save(issue(101, REPO, IssueState.CLOSED, vector(1, 0)), "Answer on #101.", NOW);
        store.save(issue(102, REPO, IssueState.CLOSED, vector(1, 0.3f)), "Answer on #102.", NOW);

        assertThat(search.findSources(REPO, 101, 5))
                .extracting(KnowledgeSource::number)
                .containsExactly(102);
    }

    @Test
    void findsNothingForAnIssueWithoutAnEmbedding() {
        store.save(issue(101, REPO, IssueState.CLOSED, vector(1, 0)), "Answer on #101.", NOW);
        issueWithoutEmbedding(200);

        assertThat(search.findSources(REPO, 200, 5)).isEmpty();
        assertThat(search.findSources(REPO, 999, 5)).isEmpty(); // not stored at all
    }

    @Test
    void findsSourcesEvenWhenManyNearerIssuesAreNotSources() {
        // The HNSW index hands out its nearest candidates in rounds of 40 and filters each round, like the
        // similar-issues
        // search (SimilarIssueSearchIndexTests). Here the first round holds no source at all.
        issue(200, REPO, IssueState.OPEN, vector(1, 0));
        store.save(issue(101, REPO, IssueState.CLOSED, vector(1, 0.5f)), "Answer on #101.", NOW);
        for (int i = 1; i <= 50; i++) {
            issue(300 + i, REPO, IssueState.CLOSED, vector(1, 0.001f * i));
        }
        // Use the HNSW index even for so few rows. Without sorting either, only the index can hand out the nearest rows
        // in order; with enable_seqscan alone, PostgreSQL reads the rows through another index and sorts them.
        jdbc.sql("SET LOCAL enable_seqscan = off").update();
        jdbc.sql("SET LOCAL enable_sort = off").update();
        long scansBefore = hnswIndexScans();

        assertThat(search.findSources(REPO, 200, 5))
                .extracting(KnowledgeSource::number)
                .containsExactly(101);
        assertThat(hnswIndexScans()).as("searches through the HNSW index").isGreaterThan(scansBefore);
    }

    @Test
    void asWhenOpenedLeavesOutSourcesClosedAfterTheIssueWasOpened() {
        // #200 was opened on 2025-03-01. #101 was closed before that and #102 after it, so on that day only #101's
        // answer existed. The reply eval (P7.4) drafts for past issues, and #102's answer would come from the future.
        issue(200, REPO, IssueState.OPEN, vector(1, 0));
        store.save(issue(101, REPO, IssueState.CLOSED, vector(1, 0.5f)), "The earlier answer.", NOW);
        store.save(issue(102, REPO, IssueState.CLOSED, vector(1, 0.1f)), "The later answer.", NOW);
        closedAt(101, "2025-02-01T00:00:00Z");
        closedAt(102, "2025-04-01T00:00:00Z");

        assertThat(search.findSources(REPO, 200, 5))
                .extracting(KnowledgeSource::number)
                .containsExactly(102, 101);
        assertThat(search.findSourcesAsWhenOpened(REPO, 200, 5))
                .extracting(KnowledgeSource::number)
                .containsExactly(101);
    }

    @Test
    void readsTheMaintainersAnswerOnAnIssue() {
        store.save(issue(101, REPO, IssueState.CLOSED, vector(1, 0)), "Use the property.", NOW);
        store.save(issue(102, REPO, IssueState.CLOSED, vector(1, 0.3f)), null, NOW); // checked, no answer

        assertThat(search.answerOn(REPO, 101)).contains("Use the property.");
        assertThat(search.answerOn(REPO, 102)).isEmpty();
        assertThat(search.answerOn(REPO, 999)).isEmpty(); // not stored at all
    }

    /** How many times this transaction has searched through the HNSW index so far. */
    private long hnswIndexScans() {
        return jdbc.sql("SELECT pg_stat_get_xact_numscans('issue_embedding_hnsw'::regclass)")
                .query(Long.class)
                .single();
    }

    private void closedAt(int number, String instant) {
        jdbc.sql("UPDATE issue SET closed_at = :closedAt WHERE repo = :repo AND number = :number")
                .param("closedAt", Instant.parse(instant).atOffset(ZoneOffset.UTC))
                .param("repo", REPO)
                .param("number", number)
                .update();
    }

    /** Stores an issue and its embedding, and returns the issue's id. */
    private long issue(int number, String repo, IssueState state, float[] vector) {
        long issueId = issueWithoutEmbedding(number, repo, state);
        StringJoiner text = new StringJoiner(",", "[", "]");
        for (float value : vector) {
            text.add(Float.toString(value));
        }
        jdbc.sql("""
                        INSERT INTO issue_embedding (issue_id, model, content_hash, embedding, created_at)
                        VALUES (:issueId, 'all-MiniLM-L6-v2', 'hash', CAST(:embedding AS vector), :createdAt)
                        """)
                .param("issueId", issueId)
                .param("embedding", text.toString())
                .param("createdAt", NOW.atOffset(ZoneOffset.UTC))
                .update();
        return issueId;
    }

    private long issueWithoutEmbedding(int number) {
        return issueWithoutEmbedding(number, REPO, IssueState.OPEN);
    }

    private long issueWithoutEmbedding(int number, String repo, IssueState state) {
        Instant created = Instant.parse("2025-03-01T00:00:00Z");
        issueWriter.upsert(new IssueSnapshot(
                (repo.equals(REPO) ? 9_000_000L : 8_000_000L) + number,
                repo,
                number,
                "Issue #" + number,
                "Body of #" + number,
                state,
                state == IssueState.CLOSED ? "completed" : null,
                List.of(),
                "example-user-1",
                false,
                "https://github.com/" + repo + "/issues/" + number,
                1,
                created,
                created,
                state == IssueState.CLOSED ? created : null));
        return jdbc.sql("SELECT id FROM issue WHERE repo = :repo AND number = :number")
                .param("repo", repo)
                .param("number", number)
                .query(Long.class)
                .single();
    }

    /** A vector of 384 numbers that starts with {@code x, y}; the rest are 0. */
    private static float[] vector(float x, float y) {
        float[] vector = new float[DIMENSIONS];
        vector[0] = x;
        vector[1] = y;
        return vector;
    }
}
