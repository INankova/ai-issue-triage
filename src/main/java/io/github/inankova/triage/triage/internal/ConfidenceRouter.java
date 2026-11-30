package io.github.inankova.triage.triage.internal;

import io.github.inankova.triage.triage.TriageOutcome;
import io.github.inankova.triage.triage.TriageOutcome.InvalidOutput;
import io.github.inankova.triage.triage.TriageOutcome.Valid;
import io.github.inankova.triage.triage.TriageStatus;
import org.springframework.stereotype.Component;

/**
 * Decides what happens to a classification next (DESIGN §8.5). A valid result whose confidence reaches the threshold
 * is auto-accepted; anything else waits for a human. Invalid output always does, whatever the threshold.
 */
@Component
class ConfidenceRouter {

    /** {@code null} means nothing is auto-accepted. */
    private final Double threshold;

    ConfidenceRouter(TriageProperties properties) {
        this.threshold = properties.autoAcceptThreshold();
    }

    TriageStatus route(TriageOutcome outcome) {
        return switch (outcome) {
            case InvalidOutput invalid -> TriageStatus.INVALID_OUTPUT;
            case Valid valid ->
                threshold != null && valid.result().confidence() >= threshold
                        ? TriageStatus.AUTO_ACCEPTED
                        : TriageStatus.NEEDS_REVIEW;
        };
    }
}
