package io.github.inankova.triage.triage;

/** Classifies one issue with the language model (DESIGN §8). */
public interface TriageClassifier {

    /**
     * Asks the model for a category, checks the answer, and retries once with the error if it is invalid.
     *
     * @throws io.github.inankova.triage.llm.LlmException if the model can't be reached
     */
    TriageOutcome classify(String title, String body);
}
