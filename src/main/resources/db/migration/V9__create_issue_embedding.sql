-- One embedding per issue, made from its title and the start of its body (DESIGN §9, ROADMAP P5.1), for the
-- similar-issues search and duplicate detection.
CREATE TABLE issue_embedding (
    issue_id     bigint      PRIMARY KEY REFERENCES issue (id) ON DELETE CASCADE,
    model        text        NOT NULL,          -- all-MiniLM-L6-v2
    content_hash text        NOT NULL,          -- issue.content_hash it was made from: an edited issue is embedded again
    embedding    vector(384) NOT NULL,          -- all-MiniLM-L6-v2 makes 384 numbers; another size needs a migration
    created_at   timestamptz NOT NULL
);

-- HNSW is pgvector's approximate nearest-neighbour index: a search reads a few hundred vectors instead of all of them.
-- vector_cosine_ops makes it serve "ORDER BY embedding <=> :query", the cosine distance (P5.3).
CREATE INDEX issue_embedding_hnsw ON issue_embedding USING hnsw (embedding vector_cosine_ops);
