package io.github.inankova.triage.evaluation;

import java.util.List;

/** The three datasets, each sorted by issue number. */
public record DatasetSplit(List<LabelledIssue> train, List<LabelledIssue> dev, List<LabelledIssue> test) {}
