package io.github.inankova.triage.evaluation;

import java.util.List;

/** The stored eval runs, for the metrics dashboard (ROADMAP P4.4). */
public interface EvalRuns {

    /**
     * The newest run of each classifier and model on each dataset. The test split comes first, because it is the
     * number that counts (EVALUATION §6); within a dataset, the best macro-F1 first.
     */
    List<EvalRun> latest();
}
