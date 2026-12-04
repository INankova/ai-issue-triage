package io.github.inankova.triage.similarity;

import io.github.inankova.triage.issues.IssueState;
import java.time.Instant;

/**
 * An earlier issue whose text is close to another one's (ROADMAP P5.3).
 *
 * @param title untrusted issue text, so a page must escape it
 * @param similarity the cosine similarity of the two embeddings, 1 minus the cosine distance: 1 for the same direction,
 *     0 for unrelated
 */
public record SimilarIssue(
        int number, String title, String htmlUrl, IssueState state, Instant createdAt, double similarity) {}
