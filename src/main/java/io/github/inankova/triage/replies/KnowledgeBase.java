package io.github.inankova.triage.replies;

import java.util.List;
import java.util.Optional;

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

    /**
     * {@link #findSources}, but only issues that were closed before this one was opened: the answers a maintainer could
     * have pointed to on that day. The reply eval (P7.4) drafts for past issues, and a later answer would leak the
     * future into the draft.
     */
    List<KnowledgeSource> findSourcesAsWhenOpened(String repo, int number, int limit);

    /**
     * What the maintainers answered on this issue, as the knowledge base stored it; the reply eval compares drafts with
     * it (P7.4). Untrusted text from GitHub.
     *
     * @return empty if the issue isn't in the knowledge base or has no maintainer answer
     */
    Optional<String> answerOn(String repo, int number);
}
