-- Cost guardrails (ROADMAP P3.8).

-- The content hash of the issue a result was made from (issue.content_hash at classification time). When the issue's
-- hash hasn't changed since, the result is reused instead of calling the model again. Older rows have none.
ALTER TABLE triage_result ADD COLUMN content_hash text;

-- The daily budget cap sums today's llm_call costs before every call; this keeps that sum cheap as the table grows.
CREATE INDEX llm_call_created_at ON llm_call (created_at);
