package io.github.inankova.triage.evaluation;

/**
 * Anything that can put an issue into a category, so that the eval runner can measure it: the baselines (P2.6), the
 * LLM (Phase 3) and the kNN baseline (P5.6).
 */
public interface Classifier {

    /** A short name for reports, for example {@code B0-majority}. */
    String name();

    /** Classifies one issue from its title and body only. */
    Prediction classify(IssueText issue);
}
