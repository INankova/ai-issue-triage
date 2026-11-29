package io.github.inankova.triage.evaluation;

/**
 * A duplicate issue and the earlier issue it duplicates, both by number: one row of the duplicate ground truth.
 *
 * @param rule how the original was found, so later evaluations can keep only the stricter rule if they need to
 */
public record DuplicatePair(int duplicate, int original, DuplicateRule rule) {}
