package io.github.inankova.triage.similarity.internal;

import io.github.inankova.triage.issues.IssueState;
import io.github.inankova.triage.similarity.SimilarIssue;
import io.github.inankova.triage.similarity.SimilarIssues;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The similar-issues search in one SQL query (ROADMAP P5.3). {@code <=>} is pgvector's cosine distance, and the HNSW
 * index (migration V9) serves {@code ORDER BY embedding <=> …}.
 *
 * <p>The query joins the {@code issue} table, which belongs to the issues module. That is on purpose: the "created
 * before" filter has to be in the same query as the vector search, or the index can't apply it while it searches.
 */
@Component
class SimilarIssueSearch implements SimilarIssues {

    private final JdbcClient jdbc;

    SimilarIssueSearch(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true) // SET LOCAL below lasts until this transaction ends
    public List<SimilarIssue> findSimilar(String repo, int number, int limit) {
        // The HNSW index hands out its nearest candidates in rounds of 40 (hnsw.ef_search), and the filter runs on each
        // round. Without iterative scanning it stops after the first round, which for an early issue holds mostly
        // newer ones: #30001 got 1 result instead of 5 on the real data. strict_order keeps reading rounds until the
        // limit is reached, and keeps the exact order.
        jdbc.sql("SET LOCAL hnsw.iterative_scan = strict_order").update();
        // LATERAL runs the inner query once for the issue we search from, so it can use that issue's embedding and
        // creation time. Only issues of the same repository count: numbers and links mean nothing across repositories,
        // and a webhook can bring in issues of another one (P6.4).
        return jdbc.sql("""
                        SELECT i.number, i.title, i.html_url, i.state, i.created_at, 1 - nearest.distance AS similarity
                        FROM issue query_issue
                        JOIN issue_embedding query_embedding ON query_embedding.issue_id = query_issue.id
                        CROSS JOIN LATERAL (
                            SELECT e.issue_id, e.embedding <=> query_embedding.embedding AS distance
                            FROM issue_embedding e
                            JOIN issue candidate ON candidate.id = e.issue_id
                            WHERE candidate.repo = query_issue.repo
                              AND candidate.created_at < query_issue.created_at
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
                .query((rs, row) -> new SimilarIssue(
                        rs.getInt("number"),
                        rs.getString("title"),
                        rs.getString("html_url"),
                        IssueState.valueOf(rs.getString("state")),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                        rs.getDouble("similarity")))
                .list();
    }
}
