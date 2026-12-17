-- Turns a COPY of the development database into the public demo's snapshot (ROADMAP P8.4, ADR-0015). Never run it on
-- the development database itself: it deletes data. Run it in one transaction:
--
--   psql --single-transaction -v ON_ERROR_STOP=1 -U triage -d triage_demo -f demo-snapshot.sql
--
-- docs/OPERATIONS.md, "Deploying the demo", has every step. The snapshot goes to the demo's database, never into git.
--
-- The demo shows the issues that have a result: their title, labels, text and results. Every other issue keeps only
-- what the similar-issues panel and the links to GitHub need: its number, title, state, link and embedding. Nothing
-- else is shown, so nothing else is kept. DemoSnapshotScriptTests checks each statement.

-- The issues the demo shows in full. ON COMMIT DROP removes the table with the transaction. Without a transaction
-- (psql without --single-transaction) it is gone after this statement, so the next one fails before changing anything.
CREATE TEMPORARY TABLE shown_issue ON COMMIT DROP AS
SELECT issue_id FROM triage_result
UNION
SELECT issue_id FROM reply_draft
UNION
SELECT issue_id FROM duplicate_candidate;

UPDATE issue SET body = NULL WHERE id NOT IN (SELECT issue_id FROM shown_issue);

-- No page shows who wrote an issue or a comment, or what the comments say.
UPDATE issue SET author_login = '';
DELETE FROM issue_comment;

-- Only drafting replies reads the knowledge sources, and the demo drafts none; no page reads the cross-references.
DELETE FROM knowledge_source;
DELETE FROM issue_cross_reference;

-- The work queue and the import history belong to the development machine.
DELETE FROM job;
DELETE FROM import_run;
