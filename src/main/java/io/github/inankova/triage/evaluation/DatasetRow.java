package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.issues.GroundTruth;

/** One row of a dataset split file: an issue number and its expected labels. */
public record DatasetRow(int number, GroundTruth truth) {}
