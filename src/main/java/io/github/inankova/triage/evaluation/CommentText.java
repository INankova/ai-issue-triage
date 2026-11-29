package io.github.inankova.triage.evaluation;

/**
 * What {@link DuplicatePairs} needs to know about a comment.
 *
 * @param authorAssociation the author's role in the repository, such as {@code MEMBER} or {@code NONE}
 */
public record CommentText(String authorAssociation, String body) {}
