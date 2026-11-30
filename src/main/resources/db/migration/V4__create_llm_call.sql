-- Every call to a language model, whether it worked or not: the audit trail and the source of every cost number
-- (DESIGN §7, §14, ROADMAP P3.1). Written only by the llm module's gateway.
CREATE TABLE llm_call (
    id             bigint        GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    purpose        text          NOT NULL,            -- what the call was for: triage, smoke, ...
    provider       text          NOT NULL,            -- ollama, anthropic, ...
    model          text          NOT NULL,            -- the exact model that answered, such as llama3.2:latest
    prompt_version text,                              -- v1, v2, ...; NULL for an unversioned prompt
    input_tokens   integer       NOT NULL,
    output_tokens  integer       NOT NULL,
    cost_usd       numeric(12,8) NOT NULL,            -- 0 for local models; 8 decimals because one call can cost < 1 cent
    latency_ms     bigint        NOT NULL,
    status         text          NOT NULL CHECK (status IN ('OK', 'ERROR')),
    error          text,                              -- why the call failed; NULL when it worked
    created_at     timestamptz   NOT NULL             -- when the call started
);
