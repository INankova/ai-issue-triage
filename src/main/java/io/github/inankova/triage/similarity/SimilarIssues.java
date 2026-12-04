package io.github.inankova.triage.similarity;

import java.util.List;

/** Finds issues like a given one by their embeddings (DESIGN §9 step 3, ROADMAP P5.3). */
public interface SimilarIssues {

    /**
     * The issues most like this one, most similar first. Only issues created before it count, as a duplicate's
     * original always came first, and never the issue itself.
     *
     * @return at most {@code limit} issues; empty if the issue isn't stored or has no embedding yet
     */
    List<SimilarIssue> findSimilar(String repo, int number, int limit);
}
