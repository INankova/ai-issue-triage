package io.github.inankova.triage.similarity;

/**
 * The two-stage duplicate check (DESIGN §9, ROADMAP P5.5): the embedding search finds the nearest earlier issues, then
 * a language model judges whether one of them reports the same problem. Its verdict is a suggestion for a reviewer; it
 * never closes or labels anything by itself (CLAUDE.md).
 */
public interface DuplicateDetector {

    /**
     * Decides for a stored issue, without storing anything; the duplicate eval (P5.5) uses this.
     *
     * @throws IllegalArgumentException if the issue isn't stored
     * @throws io.github.inankova.triage.llm.LlmException if the model can't be reached
     */
    DuplicateDecision judge(String repo, int number);

    /** {@link #judge}, then stores the decision in {@code duplicate_candidate}, unless no model was asked. */
    DuplicateDecision check(String repo, int number);
}
