package io.github.inankova.triage.replies.internal;

import io.github.inankova.triage.replies.KnowledgeBase;
import io.github.inankova.triage.replies.KnowledgeSource;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The knowledge-base search in one SQL query (ROADMAP P7.1), built like the similar-issues search (P5.3): {@code <=>}
 * is pgvector's cosine distance, served by the HNSW index on {@code issue_embedding}.
 *
 * <p>The query reads two tables of other modules: {@code issue} (issues module) and {@code issue_embedding}
 * (similarity module). That is on purpose: the filters have to be in the same query as the vector search, or the index
 * can't apply them while it searches, and the vectors are the ones the similarity module already made (ADR-0013).
 */
@Component
class KnowledgeBaseSearch implements KnowledgeBase {

    private final JdbcClient jdbc;

    KnowledgeBaseSearch(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true) // SET LOCAL below lasts until this transaction ends
    public List<KnowledgeSource> findSources(String repo, int number, int limit) {
        // About a quarter of the issues are sources, so the nearest 40 that the index hands out in its first round may
        // hold none. strict_order keeps reading rounds until the limit is reached, and keeps the exact order.
        jdbc.sql("SET LOCAL hnsw.iterative_scan = strict_order").update();
        // Only answered issues that are still closed count: an issue reopened after its answer wasn't solved by it.
        return jdbc.sql("""
                        SELECT i.number, i.title, i.html_url, nearest.answer, 1 - nearest.distance AS similarity
                        FROM issue query_issue
                        JOIN issue_embedding query_embedding ON query_embedding.issue_id = query_issue.id
                        CROSS JOIN LATERAL (
                            SELECT e.issue_id, source.answer, e.embedding <=> query_embedding.embedding AS distance
                            FROM issue_embedding e
                            JOIN knowledge_source source ON source.issue_id = e.issue_id
                            JOIN issue candidate ON candidate.id = e.issue_id
                            WHERE source.answer IS NOT NULL
                              AND candidate.state = 'CLOSED'
                              AND candidate.repo = query_issue.repo
                              AND e.issue_id <> query_issue.id
                            ORDER BY e.embedding <=> query_embedding.embedding
                            LIMIT :limit
                        ) nearest
                        JOIN issue i ON i.id = nearest.issue_id
                        WHERE query_issue.repo = :repo AND query_issue.number = :number
                        ORDER BY nearest.distance
                        """)
                .param("repo", repo)
                .param("number", number)
                .param("limit", limit)
                .query((rs, row) -> new KnowledgeSource(
                        rs.getInt("number"),
                        rs.getString("title"),
                        rs.getString("html_url"),
                        rs.getString("answer"),
                        rs.getDouble("similarity")))
                .list();
    }
}
