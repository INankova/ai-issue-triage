package io.github.inankova.triage.issues;

/**
 * What {@link IssueWriter#upsert} stored.
 *
 * @param id the issue's id in this database
 * @param contentHash the hash of its title and body, as stored now
 * @param textChanged whether the issue is new or its title or body differ from what was stored before
 */
public record UpsertedIssue(long id, String contentHash, boolean textChanged) {}
