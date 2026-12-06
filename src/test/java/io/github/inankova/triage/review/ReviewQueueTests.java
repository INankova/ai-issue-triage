package io.github.inankova.triage.review;

import static io.github.inankova.triage.issues.Category.BUG;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.inankova.triage.triage.TriageStatus;
import io.github.inankova.triage.triage.TriagedIssue;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The issue a reviewer is offered next, after deciding on one (ROADMAP P8.7). */
class ReviewQueueTests {

    @Test
    void theNextIssueIsTheFirstOneThatWaits() {
        // ReviewService sorts the waiting issues least certain first, so the first one is the next to review.
        ReviewQueue queue = new ReviewQueue(List.of(waiting(201), waiting(202)), 0, 0);

        assertThat(queue.next()).map(TriagedIssue::number).contains(201);
    }

    @Test
    void nothingIsNextWhenNothingWaits() {
        assertThat(new ReviewQueue(List.of(), 3, 0).next()).isEmpty();
    }

    private static TriagedIssue waiting(int number) {
        return new TriagedIssue(
                number, "Issue " + number, BUG, null, 0.5, TriageStatus.NEEDS_REVIEW, Instant.EPOCH, number);
    }
}
