package io.github.inankova.triage.issues;

/**
 * The correct answer for an issue, derived from its maintainers' labels: what a perfect triage would say.
 *
 * @param regression whether the bug used to work in an earlier version; only ever true for {@link Category#BUG}
 */
public record GroundTruth(Category category, boolean regression) {}
