package io.github.inankova.triage.evaluation;

/**
 * What a classifier sees of an issue: the title and the body, nothing else. Labels, comments and closing information
 * would give the answer away (EVALUATION §5).
 */
public record IssueText(String title, String body) {}
