package io.github.inankova.triage.issues;

/**
 * An issue's id and the hash of its title and body, without loading the text (ROADMAP P5.2). Code that keeps something
 * made from the text, such as an embedding, compares hashes to find what changed.
 */
public record IssueContentHash(long id, String contentHash) {}
