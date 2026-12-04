package io.github.inankova.triage.similarity.internal;

import io.github.inankova.triage.issues.IssueContentHash;
import java.util.List;
import java.util.Map;

/** Which issues still need an embedding (ROADMAP P5.2). */
final class EmbeddingBacklog {

    private EmbeddingBacklog() {}

    /**
     * The ids of the issues that have no embedding, or one made from an older text, in the order of {@code issues}.
     *
     * @param embedded the content hash each stored embedding was made from, by issue id
     */
    static List<Long> of(List<IssueContentHash> issues, Map<Long, String> embedded) {
        return issues.stream()
                .filter(issue -> !issue.contentHash().equals(embedded.get(issue.id())))
                .map(IssueContentHash::id)
                .toList();
    }
}
