-- A reviewer's decision on one classification (DESIGN §7, ROADMAP P4.2): accept the model's category, or correct it.
-- One decision per classification (the UNIQUE): a new classification of the issue gets a decision of its own.
-- The reviewer's name comes with sign-in (P4.5).
CREATE TABLE review_decision (
    id                 bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    triage_result_id   bigint      NOT NULL UNIQUE REFERENCES triage_result (id) ON DELETE CASCADE,
    decision           text        NOT NULL CHECK (decision IN ('ACCEPT', 'CORRECT')),
    corrected_category text        CHECK (corrected_category IN ('BUG', 'ENHANCEMENT', 'DOCUMENTATION', 'QUESTION',
                                                                 'INVALID')),
    created_at         timestamptz NOT NULL,
    -- A correction names the right category; an acceptance keeps the model's, so it names none.
    CHECK ((decision = 'CORRECT') = (corrected_category IS NOT NULL))
);
