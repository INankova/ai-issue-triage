package io.github.inankova.triage.triage;

/** Classifies one issue with the language model (DESIGN §8). */
public interface TriageClassifier {

    /** The purpose its model calls are logged under in {@code llm_call}. */
    String PURPOSE = "triage";

    /**
     * Asks the model for a category, checks the answer, and retries once with the error if it is invalid.
     *
     * @throws io.github.inankova.triage.llm.LlmException if the model can't be reached
     */
    TriageOutcome classify(String title, String body);

    /** The prompt version in use, such as {@code v1} ({@code triage.classification.prompt-version}). */
    String promptVersion();

    /** Whether the answer's JSON Schema is sent with each request ({@code triage.classification.structured-output}). */
    boolean structuredOutput();
}
