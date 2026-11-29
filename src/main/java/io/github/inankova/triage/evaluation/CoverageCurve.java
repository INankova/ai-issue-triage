package io.github.inankova.triage.evaluation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Coverage against precision for every confidence threshold (EVALUATION §3.1, DESIGN §8.5). A higher threshold accepts
 * fewer issues automatically, but usually more of them are right. The curve answers the production question: how much
 * can be auto-accepted while keeping, say, 95% precision?
 *
 * @param points one per distinct confidence, from the highest threshold to the lowest
 */
public record CoverageCurve(List<CoveragePoint> points) {

    public static CoverageCurve of(List<EvalOutcome> outcomes) {
        List<EvalOutcome> byConfidence = outcomes.stream()
                .sorted(Comparator.comparingDouble(EvalOutcome::confidence).reversed())
                .toList();
        List<CoveragePoint> points = new ArrayList<>();
        int correct = 0;
        for (int i = 0; i < byConfidence.size(); i++) {
            EvalOutcome outcome = byConfidence.get(i);
            if (outcome.correct()) {
                correct++;
            }
            // Issues with the same confidence are accepted together, so a point comes after the last of them.
            boolean lastWithThisConfidence =
                    i == byConfidence.size() - 1 || byConfidence.get(i + 1).confidence() != outcome.confidence();
            if (lastWithThisConfidence) {
                int accepted = i + 1;
                points.add(new CoveragePoint(
                        outcome.confidence(),
                        accepted,
                        correct,
                        Ratio.of(accepted, byConfidence.size()),
                        Ratio.of(correct, accepted)));
            }
        }
        return new CoverageCurve(List.copyOf(points));
    }

    /**
     * The point with the largest coverage whose precision is at least the target, that is the lowest threshold that
     * still reaches it. Precision doesn't always rise with the threshold, so every point is checked.
     */
    public Optional<CoveragePoint> bestAt(double targetPrecision) {
        return points.stream()
                .filter(point -> point.precision() >= targetPrecision)
                .max(Comparator.comparingInt(CoveragePoint::accepted));
    }

    /** The share of issues that can be auto-accepted at the target precision, or 0 if no threshold reaches it. */
    public double coverageAt(double targetPrecision) {
        return bestAt(targetPrecision).map(CoveragePoint::coverage).orElse(0.0);
    }
}
