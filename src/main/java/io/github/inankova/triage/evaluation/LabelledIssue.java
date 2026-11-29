package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.issues.GroundTruth;
import java.time.Instant;

/**
 * An issue that passed the noise filter and has a category: one row of an evaluation dataset.
 *
 * @param createdAt decides which time window, and so which split, the issue falls in
 */
public record LabelledIssue(int number, Instant createdAt, GroundTruth truth) {}
