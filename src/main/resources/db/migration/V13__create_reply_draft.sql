-- Suggested replies (DESIGN §10, ROADMAP P7.2): one row per draft, valid or not. Only a human approves a draft (P7.3),
-- and nothing is posted to GitHub.
CREATE TABLE reply_draft (
    id             bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    issue_id       bigint      NOT NULL REFERENCES issue (id) ON DELETE CASCADE,
    content_hash   text        NOT NULL,              -- issue.content_hash it was drafted for
    status         text        NOT NULL CHECK (status IN ('DRAFT', 'INVALID_OUTPUT', 'APPROVED', 'REJECTED')),
    kind           text        CHECK (kind IN ('ANSWER', 'NEEDS_INFO', 'STACK_OVERFLOW')),
    body_markdown  text,                              -- untrusted model output: a page escapes it
    citations      integer[]   NOT NULL DEFAULT '{}', -- the sources the body cites, as issue numbers
    sources        integer[]   NOT NULL DEFAULT '{}', -- the sources the model was shown, nearest first
    error          text,                              -- why the answer was invalid
    llm_call_id    bigint      REFERENCES llm_call (id), -- the call of the last attempt; null for the fixed reply
    prompt_version text        NOT NULL,              -- v1, ..., or stack-overflow-v1 for the fixed reply
    model          text,                              -- null for the fixed reply
    attempts       smallint    NOT NULL CHECK (attempts >= 0), -- 0 for the fixed reply, 2 when the retry was needed
    created_at     timestamptz NOT NULL,
    -- An invalid answer has only its error; every other draft has a kind and a body, and no error.
    CHECK (CASE WHEN status = 'INVALID_OUTPUT'
                THEN error IS NOT NULL AND kind IS NULL AND body_markdown IS NULL
                ELSE error IS NULL AND kind IS NOT NULL AND body_markdown IS NOT NULL
           END)
);
CREATE INDEX reply_draft_issue_id ON reply_draft (issue_id);
