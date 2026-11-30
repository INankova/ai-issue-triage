-- One row per classification of an issue (DESIGN §7, ROADMAP P3.4). An issue can have several, for example one per
-- prompt version. needs_info from DESIGN §7 is left out until it has ground truth (P3.2).
CREATE TABLE triage_result (
    id             bigint           GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    issue_id       bigint           NOT NULL REFERENCES issue (id) ON DELETE CASCADE,
    llm_call_id    bigint           NOT NULL REFERENCES llm_call (id), -- the call that gave this answer (the retry, if any)
    prompt_version text             NOT NULL,
    model          text             NOT NULL,
    category       text             CHECK (category IN ('BUG', 'ENHANCEMENT', 'DOCUMENTATION', 'QUESTION', 'INVALID')),
    is_regression  boolean,
    confidence     double precision CHECK (confidence BETWEEN 0 AND 1),
    rationale      text,
    status         text             NOT NULL CHECK (status IN ('AUTO_ACCEPTED', 'NEEDS_REVIEW', 'INVALID_OUTPUT')),
    error          text,                                               -- why the answer was invalid
    attempts       smallint         NOT NULL CHECK (attempts >= 1),     -- 2 when the first answer was invalid
    created_at     timestamptz      NOT NULL,
    -- A valid result has every answer field and no error; an invalid one has only the error.
    CHECK (CASE WHEN status = 'INVALID_OUTPUT'
                THEN category IS NULL AND is_regression IS NULL AND confidence IS NULL AND rationale IS NULL
                     AND error IS NOT NULL
                ELSE category IS NOT NULL AND is_regression IS NOT NULL AND confidence IS NOT NULL
                     AND rationale IS NOT NULL AND error IS NULL
           END)
);
CREATE INDEX triage_result_issue_id ON triage_result (issue_id);
