package io.github.inankova.triage.issues;

/**
 * A domain event: an issue was stored for the first time, or its title or body changed (ROADMAP P6.3). Other modules
 * listen for it to queue their work on the new text; a resync that only changes labels or comments doesn't publish it.
 *
 * <p>{@link IssueWriter} publishes it inside the upsert's transaction, and the listeners run in that transaction too,
 * so a job they queue is stored exactly when the issue is (DESIGN §11).
 *
 * @param issueId the issue's id in this database
 * @param contentHash the hash of its new title and body
 * @param state whether the issue is open or closed now
 */
public record IssueTextChanged(long issueId, String contentHash, IssueState state) {}
