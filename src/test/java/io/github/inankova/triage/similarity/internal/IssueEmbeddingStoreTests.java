package io.github.inankova.triage.similarity.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.entry;

import io.github.inankova.triage.TestcontainersConfiguration;
import io.github.inankova.triage.issues.IssueSnapshot;
import io.github.inankova.triage.issues.IssueState;
import io.github.inankova.triage.issues.IssueWriter;
import io.github.inankova.triage.similarity.internal.IssueEmbeddingStore.StoredEmbedding;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Storing issue embeddings in {@code issue_embedding} (migration V9, ROADMAP P5.1). */
@DataJpaTest
@Import({TestcontainersConfiguration.class, IssueWriter.class})
class IssueEmbeddingStoreTests {

    private static final Instant NOW = Instant.parse("2026-12-04T09:00:00Z");

    private final IssueWriter issueWriter;

    private final JdbcClient jdbc;

    private final IssueEmbeddingStore store;

    private long issueId;

    IssueEmbeddingStoreTests(@Autowired IssueWriter issueWriter, @Autowired JdbcClient jdbc) {
        this.issueWriter = issueWriter;
        this.jdbc = jdbc;
        this.store = new IssueEmbeddingStore(jdbc);
    }

    @BeforeEach
    void storeAnIssue() {
        issueWriter.upsert(new IssueSnapshot(
                9_000_101L,
                "spring-projects/spring-boot",
                101,
                "Startup fails after upgrade",
                "Body of #101",
                IssueState.CLOSED,
                "completed",
                List.of("type: bug"),
                "example-user-1",
                false,
                "https://github.com/spring-projects/spring-boot/issues/101",
                0,
                Instant.parse("2025-03-01T00:00:00Z"),
                Instant.parse("2025-03-02T00:00:00Z"),
                Instant.parse("2025-03-02T00:00:00Z")));
        issueId = jdbc.sql("SELECT id FROM issue WHERE number = 101")
                .query(Long.class)
                .single();
    }

    @Test
    void savesAnEmbeddingAndReadsItBack() {
        float[] vector = vector(0.001f);

        store.save(issueId, "all-MiniLM-L6-v2", "hash-1", vector, NOW);

        StoredEmbedding stored = store.find(issueId).orElseThrow();
        assertThat(stored.model()).isEqualTo("all-MiniLM-L6-v2");
        assertThat(stored.contentHash()).isEqualTo("hash-1");
        assertThat(stored.vector()).containsExactly(vector);
    }

    @Test
    void replacesTheEmbeddingWhenAnIssueIsEmbeddedAgain() {
        // One embedding per issue: after an edit (a new content hash) the new one replaces the old.
        store.save(issueId, "all-MiniLM-L6-v2", "hash-1", vector(0.001f), NOW);
        store.save(issueId, "all-MiniLM-L6-v2", "hash-2", vector(0.002f), NOW.plusSeconds(60));

        StoredEmbedding stored = store.find(issueId).orElseThrow();
        assertThat(stored.contentHash()).isEqualTo("hash-2");
        assertThat(stored.vector()).containsExactly(vector(0.002f));
    }

    @Test
    void listsTheContentHashOfEveryStoredEmbedding() {
        assertThat(store.contentHashes()).isEmpty();

        store.save(issueId, "all-MiniLM-L6-v2", "hash-1", vector(0.001f), NOW);

        assertThat(store.contentHashes()).containsExactly(entry(issueId, "hash-1"));
    }

    @Test
    void findsNothingForAnIssueWithoutAnEmbedding() {
        assertThat(store.find(issueId)).isEmpty();
    }

    @Test
    void refusesAVectorOfTheWrongSize() {
        // Another model has another size; the column is fixed at 384, so that needs a migration (DESIGN §7).
        assertThatIllegalArgumentException()
                .isThrownBy(() -> store.save(issueId, "nomic-embed-text", "hash-1", new float[768], NOW))
                .withMessageContaining("384")
                .withMessageContaining("768");
    }

    @Test
    void theMigrationCreatesAnHnswIndexForCosineDistance() {
        String index = jdbc.sql("SELECT indexdef FROM pg_indexes WHERE indexname = 'issue_embedding_hnsw'")
                .query(String.class)
                .single();

        assertThat(index).contains("USING hnsw").contains("vector_cosine_ops");
    }

    /** 384 numbers: step, 2 × step, 3 × step, … */
    private static float[] vector(float step) {
        float[] vector = new float[IssueEmbeddingStore.DIMENSIONS];
        for (int i = 0; i < vector.length; i++) {
            vector[i] = (i + 1) * step;
        }
        return vector;
    }
}
