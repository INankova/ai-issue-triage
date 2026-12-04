-- One row per duplicate check of an issue (DESIGN §7 and §9, ROADMAP P5.5): the earlier issues the judge was shown and
-- what it decided. A suggestion for a reviewer; nothing acts on it by itself (CLAUDE.md).
CREATE TABLE duplicate_candidate (
    id                    bigint           GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    issue_id              bigint           NOT NULL REFERENCES issue (id) ON DELETE CASCADE,
    candidates            integer[]        NOT NULL,         -- issue numbers shown to the judge, nearest first
    status                text             NOT NULL CHECK (status IN ('DUPLICATE', 'NOT_DUPLICATE', 'INVALID_OUTPUT')),
    duplicate_of_issue_id bigint           REFERENCES issue (id) ON DELETE CASCADE, -- the original the judge chose
    confidence            double precision CHECK (confidence BETWEEN 0 AND 1),
    rationale             text,
    error                 text,                              -- why the answer stayed invalid
    llm_call_id           bigint           NOT NULL REFERENCES llm_call (id), -- the call of the last attempt
    prompt_version        text             NOT NULL,
    model                 text             NOT NULL,
    attempts              smallint         NOT NULL CHECK (attempts >= 1),
    created_at            timestamptz      NOT NULL,
    -- Only a DUPLICATE names an original; only an INVALID_OUTPUT has an error and no answer.
    CHECK ((status = 'DUPLICATE') = (duplicate_of_issue_id IS NOT NULL)),
    CHECK (CASE WHEN status = 'INVALID_OUTPUT'
                THEN error IS NOT NULL AND confidence IS NULL AND rationale IS NULL
                ELSE error IS NULL AND confidence IS NOT NULL AND rationale IS NOT NULL
           END)
);
CREATE INDEX duplicate_candidate_issue_id ON duplicate_candidate (issue_id);
