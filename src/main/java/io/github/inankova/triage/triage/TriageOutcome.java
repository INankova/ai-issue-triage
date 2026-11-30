package io.github.inankova.triage.triage;

/**
 * What came of classifying one issue: either a checked result, or an answer that stayed invalid after the retry
 * (DESIGN §8.4). It is a sealed interface, so a {@code switch} over it must handle both cases.
 */
public sealed interface TriageOutcome {

    /** The {@code llm_call} row of the last call: the one that produced the result or the last invalid answer. */
    long callId();

    /** The exact model that answered, such as {@code llama3.2}. */
    String model();

    /** The prompt version used, such as {@code v1}. */
    String promptVersion();

    /** How many calls it took: 1, or 2 when the first answer was invalid. */
    int attempts();

    /** The model's answer passed every check. */
    record Valid(TriageResult result, long callId, String model, String promptVersion, int attempts)
            implements TriageOutcome {}

    /**
     * Both answers were invalid. The issue goes to the review queue with status {@code INVALID_OUTPUT}.
     *
     * @param error what was wrong with the last answer
     */
    record InvalidOutput(String error, long callId, String model, String promptVersion, int attempts)
            implements TriageOutcome {}
}
