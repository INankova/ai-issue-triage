-- The knowledge base for suggested replies (DESIGN §10, ROADMAP P7.1): what the maintainers answered on closed issues.
-- One row per closed issue that was checked, answered or not, so a stopped build continues where it stopped. The search
-- uses the issue's vector in issue_embedding (ADR-0013), so this table holds no vectors of its own.
CREATE TABLE knowledge_source (
    issue_id   bigint      PRIMARY KEY REFERENCES issue (id) ON DELETE CASCADE,
    answer     text,                    -- the maintainers' comments, oldest first; null: no answer, so not a source
    checked_at timestamptz NOT NULL     -- an issue updated on GitHub since then is checked again
);
