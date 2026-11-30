package io.github.inankova.triage.triage.internal;

import static io.github.inankova.triage.issues.Category.BUG;
import static io.github.inankova.triage.triage.TriageStatus.AUTO_ACCEPTED;
import static io.github.inankova.triage.triage.TriageStatus.INVALID_OUTPUT;
import static io.github.inankova.triage.triage.TriageStatus.NEEDS_REVIEW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import io.github.inankova.triage.triage.TriageOutcome;
import io.github.inankova.triage.triage.TriageOutcome.InvalidOutput;
import io.github.inankova.triage.triage.TriageOutcome.Valid;
import io.github.inankova.triage.triage.TriageResult;
import org.junit.jupiter.api.Test;

/** Splitting valid results into auto-accepted and needs-review by a confidence threshold (DESIGN §8.5, P3.5). */
class ConfidenceRouterTests {

    @Test
    void acceptsAResultAtOrAboveTheThreshold() {
        ConfidenceRouter router = routerWithThreshold(0.85);

        assertThat(router.route(valid(0.85))).isEqualTo(AUTO_ACCEPTED); // exactly the threshold counts
        assertThat(router.route(valid(0.9))).isEqualTo(AUTO_ACCEPTED);
        assertThat(router.route(valid(1.0))).isEqualTo(AUTO_ACCEPTED);
    }

    @Test
    void sendsAResultBelowTheThresholdToReview() {
        ConfidenceRouter router = routerWithThreshold(0.85);

        assertThat(router.route(valid(0.84))).isEqualTo(NEEDS_REVIEW);
        assertThat(router.route(valid(0.0))).isEqualTo(NEEDS_REVIEW);
    }

    @Test
    void sendsEveryResultToReviewWhenNoThresholdIsSet() {
        // The default until P3.6 picks a threshold on the dev split: a model can say 1.0 and be wrong.
        ConfidenceRouter router = new ConfidenceRouter(new TriageProperties("v1", null, null));

        assertThat(router.route(valid(1.0))).isEqualTo(NEEDS_REVIEW);
    }

    @Test
    void keepsInvalidOutputWhateverTheThreshold() {
        TriageOutcome invalid = new InvalidOutput("the answer contains no JSON object", 2, "llama3.2", "v1", 2);

        assertThat(routerWithThreshold(0.0).route(invalid)).isEqualTo(INVALID_OUTPUT);
        assertThat(new ConfidenceRouter(new TriageProperties("v1", null, null)).route(invalid))
                .isEqualTo(INVALID_OUTPUT);
    }

    @Test
    void refusesAThresholdOutsideZeroToOne() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new TriageProperties("v1", 1.5, null))
                .withMessageContaining("auto-accept-threshold");
        assertThatIllegalArgumentException().isThrownBy(() -> new TriageProperties("v1", -0.1, null));
    }

    private static ConfidenceRouter routerWithThreshold(double threshold) {
        return new ConfidenceRouter(new TriageProperties("v1", threshold, null));
    }

    private static Valid valid(double confidence) {
        return new Valid(new TriageResult(BUG, false, confidence, "A bug."), 1, "llama3.2", "v1", 1);
    }
}
