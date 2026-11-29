package io.github.inankova.triage.evaluation;

/**
 * One point of the coverage curve: what happens if every prediction with at least this confidence is accepted without
 * a human looking at it.
 *
 * @param accepted how many issues have a confidence at or above the threshold
 * @param correct how many of those are right
 * @param coverage accepted / all issues: how much work is taken off a human
 * @param precision correct / accepted: how often an accepted category is right
 */
public record CoveragePoint(double threshold, int accepted, int correct, double coverage, double precision) {}
