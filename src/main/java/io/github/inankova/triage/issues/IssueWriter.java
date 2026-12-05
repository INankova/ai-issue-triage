package io.github.inankova.triage.issues;

import static io.github.inankova.triage.issues.SqlTimestamps.utc;

import io.github.inankova.triage.shared.PostgresText;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The only code that writes the {@code issue} table; everything else reads through {@link IssueRepository}.
 *
 * <p>Writes are upserts keyed on GitHub's id: a new issue is inserted, a known one is overwritten with GitHub's
 * current data. Running the same sync twice therefore leaves the table exactly as one run would (idempotent).
 */
@Component
public class IssueWriter {

    // The CTE reads the stored hash before the upsert: every part of one statement sees the table as it was when the
    // statement started, so RETURNING can compare the old hash with the new one. For a new issue the CTE is empty, and
    // anything IS DISTINCT FROM the resulting NULL.
    private static final String UPSERT = """
            WITH previous AS (SELECT content_hash FROM issue WHERE github_id = :githubId)
            INSERT INTO issue (github_id, repo, number, title, body, state, state_reason, labels,
                               author_login, author_is_bot, html_url, comments_count,
                               created_at, updated_at, closed_at, content_hash, synced_at)
            VALUES (:githubId, :repo, :number, :title, :body, :state, :stateReason, :labels,
                    :authorLogin, :authorIsBot, :htmlUrl, :commentsCount,
                    :createdAt, :updatedAt, :closedAt, :contentHash, now())
            ON CONFLICT (github_id) DO UPDATE SET
                repo           = EXCLUDED.repo,
                number         = EXCLUDED.number,
                title          = EXCLUDED.title,
                body           = EXCLUDED.body,
                state          = EXCLUDED.state,
                state_reason   = EXCLUDED.state_reason,
                labels         = EXCLUDED.labels,
                author_login   = EXCLUDED.author_login,
                author_is_bot  = EXCLUDED.author_is_bot,
                html_url       = EXCLUDED.html_url,
                comments_count = EXCLUDED.comments_count,
                created_at     = EXCLUDED.created_at,
                updated_at     = EXCLUDED.updated_at,
                closed_at      = EXCLUDED.closed_at,
                content_hash   = EXCLUDED.content_hash,
                synced_at      = EXCLUDED.synced_at
            RETURNING id, content_hash IS DISTINCT FROM (SELECT content_hash FROM previous) AS text_changed
            """;

    private final JdbcClient jdbc;

    private final ApplicationEventPublisher events;

    public IssueWriter(JdbcClient jdbc, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.events = events;
    }

    /**
     * Inserts the issue, or updates it if an issue with the same GitHub id is already stored. When the issue is new or
     * its text changed, it publishes {@link IssueTextChanged} in the same transaction, so whatever the listeners queue
     * is stored with the issue or not at all (ROADMAP P6.3).
     */
    @Transactional
    public UpsertedIssue upsert(IssueSnapshot issue) {
        // The hash is of the text as stored, so it is the text the model reads.
        String title = PostgresText.withoutNul(issue.title());
        String body = PostgresText.withoutNul(issue.body());
        String contentHash = ContentHash.of(title, body);
        UpsertedIssue upserted = jdbc.sql(UPSERT)
                .param("githubId", issue.githubId())
                .param("repo", issue.repo())
                .param("number", issue.number())
                .param("title", title)
                .param("body", body)
                .param("state", issue.state().name())
                .param("stateReason", issue.stateReason())
                .param("labels", issue.labels().toArray(new String[0])) // becomes a PostgreSQL text[]
                .param("authorLogin", issue.authorLogin())
                .param("authorIsBot", issue.authorIsBot())
                .param("htmlUrl", issue.htmlUrl())
                .param("commentsCount", issue.commentsCount())
                .param("createdAt", utc(issue.createdAt()))
                .param("updatedAt", utc(issue.updatedAt()))
                .param("closedAt", utc(issue.closedAt()))
                .param("contentHash", contentHash)
                .query((row, rowNumber) ->
                        new UpsertedIssue(row.getLong("id"), contentHash, row.getBoolean("text_changed")))
                .single();
        if (upserted.textChanged()) {
            events.publishEvent(new IssueTextChanged(upserted.id(), contentHash, issue.state()));
        }
        return upserted;
    }
}
