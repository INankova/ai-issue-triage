package io.github.inankova.triage.evaluation;

import java.util.List;
import java.util.Set;

/**
 * The issues the reply eval drafts for (EVALUATION §2.5, ROADMAP P7.4): dev issues that a maintainer answered, the
 * same number of each category. A draft is judged against the real answer, so an issue without one can't be in the
 * set.
 *
 * <p>Which issues have an answer depends on the knowledge base in the database, so the eval command picks the set once
 * and freezes it as {@code src/test/resources/eval/v1/replies.csv}, in the format of a split file. Every later run
 * drafts for the same issues.
 */
public final class ReplySet {

    /** 6 of each of the 5 categories make 30 replies: enough to see patterns, few enough to score by hand. */
    public static final int PER_CATEGORY = 6;

    private ReplySet() {}

    /**
     * {@link #PER_CATEGORY} answered issues of each category, or all of a category with fewer, picked with the seed
     * and sorted by number.
     */
    public static List<DatasetRow> pick(List<DatasetRow> dev, Set<Integer> answered, long seed) {
        List<DatasetRow> candidates =
                dev.stream().filter(row -> answered.contains(row.number())).toList();
        return DatasetSample.stratified(candidates, PER_CATEGORY, seed);
    }
}
