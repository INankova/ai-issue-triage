package io.github.inankova.triage.replies;

/**
 * A closed issue that a maintainer answered, found for a new issue (ROADMAP P7.1). A suggested reply may cite it.
 *
 * @param title untrusted issue text, so a page must escape it and a prompt must keep it between delimiters
 * @param answer the maintainers' comments on the issue, oldest first; text from GitHub, so it is handled like the title
 * @param similarity the cosine similarity of the two issues' embeddings: 1 for the same direction, 0 for unrelated
 */
public record KnowledgeSource(int number, String title, String htmlUrl, String answer, double similarity) {}
