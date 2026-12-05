package io.github.inankova.triage.replies;

import java.util.List;

/**
 * The knowledge base for suggested replies (DESIGN §10, ROADMAP P7.1): closed issues and what the maintainers answered
 * on them. The {@code knowledge} command builds it.
 */
public interface KnowledgeBase {

    /**
     * The answered issues most like this one, most similar first, never the issue itself. They are compared by the
     * embeddings of their title and body (ADR-0013): a new issue is a question, so it is matched with earlier questions,
     * and their answers are what a reply can use.
     *
     * @return at most {@code limit} sources; empty if the issue isn't stored or has no embedding yet
     */
    List<KnowledgeSource> findSources(String repo, int number, int limit);
}
