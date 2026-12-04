package io.github.inankova.triage.similarity.internal;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.StringJoiner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Writes and reads {@code issue_embedding} (migration V9) with plain SQL. A vector travels as pgvector's text form,
 * {@code [0.1,0.2,…]}, cast to {@code vector} in SQL, so no extra library is needed.
 */
@Component
class IssueEmbeddingStore {

    /** The size of the {@code embedding vector(384)} column, set by all-MiniLM-L6-v2. */
    static final int DIMENSIONS = 384;

    private final JdbcClient jdbc;

    IssueEmbeddingStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Saves an issue's embedding, replacing the one it had. */
    void save(long issueId, String model, String contentHash, float[] vector, Instant createdAt) {
        if (vector.length != DIMENSIONS) {
            // Clearer than PostgreSQL's "expected 384 dimensions, not 768".
            throw new IllegalArgumentException("The embedding column holds " + DIMENSIONS + " numbers, but model "
                    + model + " made " + vector.length + "; a model of another size needs a migration");
        }
        jdbc.sql("""
                        INSERT INTO issue_embedding (issue_id, model, content_hash, embedding, created_at)
                        VALUES (:issueId, :model, :contentHash, CAST(:embedding AS vector), :createdAt)
                        ON CONFLICT (issue_id) DO UPDATE
                            SET model = EXCLUDED.model,
                                content_hash = EXCLUDED.content_hash,
                                embedding = EXCLUDED.embedding,
                                created_at = EXCLUDED.created_at
                        """)
                .param("issueId", issueId)
                .param("model", model)
                .param("contentHash", contentHash)
                .param("embedding", toText(vector))
                .param("createdAt", createdAt.atOffset(ZoneOffset.UTC))
                .update();
    }

    /** The content hash each stored embedding was made from, by issue id (P5.2). */
    Map<Long, String> contentHashes() {
        Map<Long, String> hashes = new HashMap<>();
        jdbc.sql("SELECT issue_id, content_hash FROM issue_embedding").query(rs -> {
            hashes.put(rs.getLong("issue_id"), rs.getString("content_hash"));
        });
        return hashes;
    }

    Optional<StoredEmbedding> find(long issueId) {
        return jdbc.sql("""
                        SELECT issue_id, model, content_hash, embedding::text AS embedding
                        FROM issue_embedding
                        WHERE issue_id = :issueId
                        """)
                .param("issueId", issueId)
                .query((rs, row) -> new StoredEmbedding(
                        rs.getLong("issue_id"),
                        rs.getString("model"),
                        rs.getString("content_hash"),
                        fromText(rs.getString("embedding"))))
                .optional();
    }

    /** {@code [0.1,0.2,0.3]}: pgvector's text form. */
    private static String toText(float[] vector) {
        StringJoiner text = new StringJoiner(",", "[", "]");
        for (float value : vector) {
            text.add(Float.toString(value));
        }
        return text.toString();
    }

    private static float[] fromText(String text) {
        String[] values = text.substring(1, text.length() - 1).split(",");
        float[] vector = new float[values.length];
        for (int i = 0; i < values.length; i++) {
            vector[i] = Float.parseFloat(values[i]);
        }
        return vector;
    }

    /**
     * A stored embedding.
     *
     * @param vector an array, so two equal-looking records aren't {@code equals}
     */
    record StoredEmbedding(long issueId, String model, String contentHash, float[] vector) {}
}
