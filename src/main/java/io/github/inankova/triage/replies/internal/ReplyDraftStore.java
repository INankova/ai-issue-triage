package io.github.inankova.triage.replies.internal;

import io.github.inankova.triage.replies.ReplyDraft;
import io.github.inankova.triage.shared.PostgresText;
import java.time.Instant;
import java.time.ZoneOffset;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Writes {@code reply_draft} (migration V13) with plain SQL. */
@Component
class ReplyDraftStore {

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
}
