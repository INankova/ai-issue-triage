package io.github.inankova.triage.evaluation;

import java.util.List;

/**
 * Everything one dataset version contains, as written by {@link DatasetFiles}.
 *
 * @param source a short description of the data it was made from
 * @param duplicates the duplicate pairs (P2.4), sorted by duplicate number
 * @param spotCheck the pairs picked for the hand check, sorted by duplicate number
 */
public record DatasetVersion(
        SplitPlan plan,
        String source,
        DatasetSplit split,
        List<DuplicatePair> duplicates,
        List<DuplicatePair> spotCheck) {}
