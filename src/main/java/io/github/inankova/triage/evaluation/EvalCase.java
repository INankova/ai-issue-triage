package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.issues.Category;

/** One issue to evaluate: its number, the correct category and the text the classifier gets. */
public record EvalCase(int number, Category expected, IssueText text) {}
