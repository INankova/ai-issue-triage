package io.github.inankova.triage.triage;

/** Classifies a stored issue and saves the result: the whole triage of one issue (ROADMAP P3.4). */
public interface IssueTriage {

    /**
     * Reads the issue from the database, classifies it and saves the outcome in {@code triage_result}.
     *
     * @throws IllegalArgumentException if the issue isn't stored
     * @throws io.github.inankova.triage.llm.LlmException if the model can't be reached; nothing is saved then
     */
    SavedTriage triage(String repo, int number);
}
