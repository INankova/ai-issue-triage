package io.github.inankova.triage.evaluation;

import java.util.ArrayList;
import java.util.List;

/** Runs a classifier over a dataset and records what it predicted for each issue (ROADMAP P2.5). */
public final class EvalRunner {

    private EvalRunner() {}

    /** Classifies the cases one by one, in order. */
    public static List<EvalOutcome> run(Classifier classifier, List<EvalCase> cases) {
        List<EvalOutcome> outcomes = new ArrayList<>(cases.size());
        for (EvalCase evalCase : cases) {
            Prediction prediction = classifier.classify(evalCase.text());
            outcomes.add(new EvalOutcome(
                    evalCase.number(),
                    evalCase.expected(),
                    prediction.category(),
                    prediction.confidence(),
                    prediction.check()));
        }
        return outcomes;
    }
}
