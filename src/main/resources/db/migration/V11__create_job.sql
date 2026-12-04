-- The job queue (DESIGN §11, ADR-0005, ROADMAP P6.1). Workers claim due PENDING jobs with FOR UPDATE SKIP LOCKED and mark
-- them RUNNING, so two workers never take the same job.
CREATE TABLE job (
    id              bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    type            text        NOT NULL,                 -- which handler runs it, such as EMBED
    payload         jsonb       NOT NULL,                 -- the handler's input, such as {"issueId": 42}
    status          text        NOT NULL CHECK (status IN ('PENDING', 'RUNNING', 'DONE', 'DEAD')),
    attempts        integer     NOT NULL DEFAULT 0,       -- claims so far: each claim is one try
    max_attempts    integer     NOT NULL CHECK (max_attempts >= 1),
    run_after       timestamptz NOT NULL,                 -- not claimed before this time
    locked_by       text,                                 -- the worker that claimed it last
    locked_at       timestamptz,                          -- and when
    last_error      text,                                 -- why the last try failed
    idempotency_key text        NOT NULL UNIQUE,          -- the same work is queued only once
    created_at      timestamptz NOT NULL,
    updated_at      timestamptz NOT NULL,
    CHECK (attempts BETWEEN 0 AND max_attempts)
);
-- What a claim looks for: the due PENDING jobs of one type. Partial, so DONE jobs don't make it grow.
CREATE INDEX job_pending_type_run_after ON job (type, run_after) WHERE status = 'PENDING';
