package io.github.inankova.triage.similarity.internal;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.inankova.triage.TestcontainersConfiguration;
import io.github.inankova.triage.issues.IssueSnapshot;
import io.github.inankova.triage.issues.IssueState;
import io.github.inankova.triage.issues.IssueWriter;
import io.github.inankova.triage.similarity.SimilarIssue;
import java.time.Instant;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.transaction.BeforeTransaction;

/**
 * The search through the HNSW index when most of the nearest issues are newer (ROADMAP P5.3). The index hands out its
 * nearest candidates in rounds of 40 ({@code hnsw.ef_search}), and the "created before" filter runs on each round. If
 * the first round holds only newer issues, a search without iterative scanning comes back empty; on the real data #30001
 * got 1 result instead of 5.
 *
 * <p>The vectors are random but seeded, in all 384 dimensions, like real embeddings: each issue is the query issue's
 * vector plus noise, and more noise means less similar.
 */
@DataJpaTest
@Import({TestcontainersConfiguration.class, IssueWriter.class})
class SimilarIssueSearchIndexTests {

    private static final String REPO = "spring-projects/spring-boot";

    private static final Instant NOW = Instant.parse("2026-12-04T09:00:00Z");

    private final Random random = new Random(20261204);

    private final IssueWriter issueWriter;

    private final JdbcClient jdbc;

    private final IssueEmbeddingStore store;

    private final SimilarIssueSearch search;

    SimilarIssueSearchIndexTests(@Autowired IssueWriter issueWriter, @Autowired JdbcClient jdbc) {
        this.issueWriter = issueWriter;
        this.jdbc = jdbc;
        this.store = new IssueEmbeddingStore(jdbc);
        this.search = new SimilarIssueSearch(jdbc);
    }

    /** Clears away the rows earlier tests rolled back, or the index can miss rows (DESIGN §16). */
    @BeforeTransaction
    void removeRowsThatEarlierTestsRolledBack() {
        jdbc.sql("VACUUM issue_embedding").update();
    }

    @Test
    void findsTheEarlierIssuesEvenWhenManyNewerOnesAreCloser() {
        float[] query = randomVector();
        // Three earlier issues, less similar each: about 0.86, 0.71 and 0.55.
        embedded(101, "2024-01-10T00:00:00Z", plusNoise(query, 0.6f));
        embedded(102, "2024-02-10T00:00:00Z", plusNoise(query, 1.0f));
        embedded(103, "2024-03-10T00:00:00Z", plusNoise(query, 1.5f));
        embedded(200, "2025-06-01T00:00:00Z", query);
        // Fifty newer issues, all nearer than any earlier one (about 0.995): the whole first round of the index.
        for (int i = 1; i <= 50; i++) {
            embedded(300 + i, "2025-08-01T00:00:00Z", plusNoise(query, 0.1f));
        }
        // Use the HNSW index even for so few rows. Without sorting either, only the index can hand out the nearest rows
        // in order; with enable_seqscan alone, PostgreSQL reads the rows through another index and sorts them.
        jdbc.sql("SET LOCAL enable_seqscan = off").update();
        jdbc.sql("SET LOCAL enable_sort = off").update();
        long scansBefore = hnswIndexScans();

        assertThat(search.findSimilar(REPO, 200, 5))
                .extracting(SimilarIssue::number)
                .containsExactly(101, 102, 103);
        assertThat(hnswIndexScans()).as("searches through the HNSW index").isGreaterThan(scansBefore);
    }

    /** How many times this transaction has searched through the HNSW index so far. */
    private long hnswIndexScans() {
        return jdbc.sql("SELECT pg_stat_get_xact_numscans('issue_embedding_hnsw'::regclass)")
                .query(Long.class)
                .single();
    }

    private float[] randomVector() {
        float[] vector = new float[IssueEmbeddingStore.DIMENSIONS];
        for (int i = 0; i < vector.length; i++) {
            vector[i] = (float) random.nextGaussian();
        }
        return vector;
    }

    /** {@code vector} plus random noise of about {@code amount} times its length. */
    private float[] plusNoise(float[] vector, float amount) {
        float[] noise = randomVector();
        float[] result = new float[vector.length];
        for (int i = 0; i < vector.length; i++) {
            result[i] = vector[i] + amount * noise[i];
        }
        return result;
    }

    private void embedded(int number, String createdAt, float[] vector) {
        issueWriter.upsert(new IssueSnapshot(
                9_000_000L + number,
                REPO,
                number,
                "Issue #" + number,
                "Body of #" + number,
                IssueState.CLOSED,
                "completed",
                List.of(),
                "example-user-1",
                false,
                "https://github.com/spring-projects/spring-boot/issues/" + number,
                0,
                Instant.parse(createdAt),
                Instant.parse(createdAt),
                Instant.parse(createdAt)));
        long issueId = jdbc.sql("SELECT id FROM issue WHERE repo = :repo AND number = :number")
                .param("repo", REPO)
                .param("number", number)
                .query(Long.class)
                .single();
        store.save(issueId, "all-MiniLM-L6-v2", "hash-" + number, vector, NOW);
    }
}
