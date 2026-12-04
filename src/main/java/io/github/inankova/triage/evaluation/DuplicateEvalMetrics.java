package io.github.inankova.triage.evaluation;

import java.util.List;

/**
 * How good the duplicate judge's final decisions are (EVALUATION §3.2, ROADMAP P5.5), on a sample of known duplicates
 * and of issues without a known duplicate.
 *
 * @param duplicates cases whose original is known
 * @param nonDuplicates cases with no known duplicate
 * @param truePositives duplicates for which the judge chose the right original
 * @param falsePositives "duplicate" decisions that were wrong: the wrong candidate for a duplicate, or any candidate for
 *     an issue without one
 * @param retrieved duplicates whose original was among the candidates, the most the judge could have found
 * @param nonDuplicatesFlagged issues without a known duplicate that the judge called a duplicate anyway
 */
public record DuplicateEvalMetrics(
        int duplicates,
        int nonDuplicates,
        int truePositives,
        int falsePositives,
        int retrieved,
        int nonDuplicatesFlagged) {

    /**
     * One judged issue.
     *
     * @param original the known original, or {@code null} for an issue without a known duplicate
     * @param originalRetrieved whether the original was among the candidates the judge saw
     * @param judgedDuplicateOf the original the judge chose, or {@code null} for "not a duplicate" and invalid output
     */
    public record JudgedCase(Integer original, boolean originalRetrieved, Integer judgedDuplicateOf) {}

    public static DuplicateEvalMetrics of(List<JudgedCase> cases) {
        int duplicates = 0;
        int truePositives = 0;
        int falsePositives = 0;
        int retrieved = 0;
        int nonDuplicatesFlagged = 0;
        for (JudgedCase judged : cases) {
            boolean calledDuplicate = judged.judgedDuplicateOf() != null;
            if (judged.original() != null) {
                duplicates++;
                if (judged.originalRetrieved()) {
                    retrieved++;
                }
            } else if (calledDuplicate) {
                nonDuplicatesFlagged++;
            }
            if (calledDuplicate && judged.judgedDuplicateOf().equals(judged.original())) {
                truePositives++;
            } else if (calledDuplicate) {
                falsePositives++;
            }
        }
        return new DuplicateEvalMetrics(
                duplicates, cases.size() - duplicates, truePositives, falsePositives, retrieved, nonDuplicatesFlagged);
    }

    /** The share of "duplicate" decisions that named the right original. */
    public double precision() {
        return Ratio.of(truePositives, truePositives + falsePositives);
    }

    /** The share of duplicates whose original the judge found. */
    public double recall() {
        return Ratio.of(truePositives, duplicates);
    }

    /** The share of duplicates whose original was among the candidates: the ceiling for {@link #recall()}. */
    public double retrievedOriginal() {
        return Ratio.of(retrieved, duplicates);
    }

    /** The judge's own recall: of the duplicates whose original it was shown, the share it chose right. */
    public double recallWhenRetrieved() {
        return Ratio.of(truePositives, retrieved);
    }

    /** The share of issues without a known duplicate that the judge called a duplicate. */
    public double falsePositiveRate() {
        return Ratio.of(nonDuplicatesFlagged, nonDuplicates);
    }

    /**
     * The precision to expect when duplicates make up {@code share} of all issues, instead of the sample's mix. A
     * balanced sample flatters precision; in the imported data, 722 of 20,000 issues (3.6%) are duplicates.
     */
    public double precisionAtShare(double share) {
        double found = recall() * share;
        double wronglyFlagged = falsePositiveRate() * (1 - share);
        return found + wronglyFlagged == 0 ? 0 : found / (found + wronglyFlagged);
    }
}
