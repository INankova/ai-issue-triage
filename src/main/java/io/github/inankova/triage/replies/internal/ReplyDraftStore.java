package io.github.inankova.triage.replies.internal;

import io.github.inankova.triage.replies.ReplyDraft;
import io.github.inankova.triage.replies.ReplyDraft.Status;
import io.github.inankova.triage.replies.ReplyKind;
import io.github.inankova.triage.replies.ReplySource;
import io.github.inankova.triage.replies.StoredReply;
import io.github.inankova.triage.shared.PostgresText;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Writes and reads {@code reply_draft} (migrations V13 and V14) with plain SQL. */
@Component
class ReplyDraftStore {

    /** A draft with its issue's number and whether the issue's text changed since. Each query adds its WHERE. */
    private static final String SELECT_DRAFT = """
            SELECT d.id, i.repo, i.number, d.status, d.kind, d.body_markdown, d.citations, d.sources, d.error,
                   d.llm_call_id, d.model, d.prompt_version, d.attempts, d.created_at, d.decided_at,
                   d.content_hash <> i.content_hash AS issue_changed
            FROM reply_draft d
            JOIN issue i ON i.id = d.issue_id
            """;

    private final JdbcClient jdbc;

    ReplyDraftStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Stores a draft of the issue with this id.
     *
     * @param contentHash the issue's content hash when the draft was made, so an edited issue can be told apart
     * @return the new row's id
     */
    long save(long issueId, String contentHash, ReplyDraft draft, Instant createdAt) {
        return jdbc.sql("""
                        INSERT INTO reply_draft (issue_id, content_hash, status, kind, body_markdown, citations, sources,
                                                 error, llm_call_id, prompt_version, model, attempts, created_at)
                        VALUES (:issueId, :contentHash, :status, :kind, :body, :citations, :sources,
                                :error, :callId, :promptVersion, :model, :attempts, :createdAt)
                        RETURNING id
                        """)
                .param("issueId", issueId)
                .param("contentHash", contentHash)
                .param("status", draft.status().name())
                .param("kind", draft.kind() == null ? null : draft.kind().name())
                .param("body", PostgresText.withoutNul(draft.body()))
                .param("citations", draft.citations().toArray(new Integer[0])) // becomes a PostgreSQL integer[]
                .param("sources", draft.sources().toArray(new Integer[0]))
                .param("error", draft.error())
                .param("callId", draft.callId())
                .param("promptVersion", draft.promptVersion())
                .param("model", draft.model())
                .param("attempts", draft.attempts())
                .param("createdAt", createdAt.atOffset(ZoneOffset.UTC))
                .query(Long.class)
                .single();
    }

    /** The issue's newest draft: the highest id, because ids only grow. */
    Optional<StoredReply> newest(String repo, int number) {
        return jdbc.sql(SELECT_DRAFT + """
                        WHERE i.repo = :repo AND i.number = :number
                        ORDER BY d.id DESC
                        LIMIT 1
                        """)
                .param("repo", repo)
                .param("number", number)
                .query((rs, row) -> draft(rs))
                .optional()
                .map(this::withSources);
    }

    /** The draft with this id, if it is one of this issue's. */
    Optional<StoredReply> find(String repo, int number, long draftId) {
        return jdbc.sql(SELECT_DRAFT + "WHERE i.repo = :repo AND i.number = :number AND d.id = :id")
                .param("repo", repo)
                .param("number", number)
                .param("id", draftId)
                .query((rs, row) -> draft(rs))
                .optional()
                .map(this::withSources);
    }

    /**
     * Stores a reviewer's decision, unless the draft was decided already.
     *
     * @param status {@code APPROVED} or {@code REJECTED}
     * @return whether this call decided it; {@code false} when someone else did first
     */
    boolean decide(long draftId, Status status, Instant decidedAt) {
        // Only a row still in DRAFT changes, so of two clicks at the same moment only one can win: the database
        // decides.
        int updated = jdbc.sql("""
                        UPDATE reply_draft SET status = :status, decided_at = :decidedAt
                        WHERE id = :id AND status = 'DRAFT'
                        """)
                .param("status", status.name())
                .param("decidedAt", decidedAt.atOffset(ZoneOffset.UTC))
                .param("id", draftId)
                .update();
        return updated == 1;
    }

    /** A row read by {@link #SELECT_DRAFT}, before its sources get their titles. */
    private record Row(String repo, StoredReply reply) {}

    private static Row draft(ResultSet rs) throws SQLException {
        String kind = rs.getString("kind");
        ReplyDraft draft = new ReplyDraft(
                rs.getInt("number"),
                Status.valueOf(rs.getString("status")),
                kind == null ? null : ReplyKind.valueOf(kind),
                rs.getString("body_markdown"),
                integers(rs, "citations"),
                integers(rs, "sources"),
                rs.getString("error"),
                rs.getObject("llm_call_id", Long.class),
                rs.getString("model"),
                rs.getString("prompt_version"),
                rs.getInt("attempts"));
        OffsetDateTime decidedAt = rs.getObject("decided_at", OffsetDateTime.class);
        StoredReply reply = new StoredReply(
                rs.getLong("id"),
                draft,
                List.of(), // filled in by withSources
                rs.getBoolean("issue_changed"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                decidedAt == null ? null : decidedAt.toInstant());
        return new Row(rs.getString("repo"), reply);
    }

    /** A PostgreSQL {@code integer[]} column as a list. */
    private static List<Integer> integers(ResultSet rs, String column) throws SQLException {
        Integer[] values = (Integer[]) rs.getArray(column).getArray();
        return Arrays.asList(values);
    }

    /** Adds each source's title and link, in the order the model saw the sources. */
    private StoredReply withSources(Row row) {
        StoredReply reply = row.reply();
        List<Integer> numbers = reply.draft().sources();
        if (numbers.isEmpty()) {
            return reply; // "IN ()" isn't valid SQL
        }
        Map<Integer, IssueLink> stored = jdbc
                .sql("SELECT number, title, html_url FROM issue WHERE repo = :repo AND number IN (:numbers)")
                .param("repo", row.repo())
                .param("numbers", numbers)
                .query((rs, n) -> new IssueLink(rs.getInt("number"), rs.getString("title"), rs.getString("html_url")))
                .list()
                .stream()
                .collect(Collectors.toMap(IssueLink::number, Function.identity()));
        List<ReplySource> sources = numbers.stream()
                .map(number -> {
                    IssueLink issue = stored.get(number); // null if the issue is no longer stored
                    return new ReplySource(
                            number,
                            issue == null ? null : issue.title(),
                            issue == null ? null : issue.htmlUrl(),
                            reply.draft().citations().contains(number));
                })
                .toList();
        return new StoredReply(
                reply.id(), reply.draft(), sources, reply.issueChanged(), reply.createdAt(), reply.decidedAt());
    }

    private record IssueLink(int number, String title, String htmlUrl) {}
}
