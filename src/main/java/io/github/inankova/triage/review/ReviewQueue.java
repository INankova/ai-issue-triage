package io.github.inankova.triage.review;

import io.github.inankova.triage.triage.TriageStatus;
import io.github.inankova.triage.triage.TriagedIssue;
import java.util.List;
import java.util.Optional;

/**
 * What waits for a reviewer, and how every classified issue splits up (ROADMAP P4.3). Each issue counts once, by its
 * newest classification: reviewed if someone decided on it, otherwise by its status.
 *
 * @param waiting undecided issues that need a human (needs review or invalid output), least certain first
 * @param reviewed issues whose newest classification has a decision
 * @param autoAccepted undecided issues the confidence threshold accepted
 */
public record ReviewQueue(List<TriagedIssue> waiting, int reviewed, int autoAccepted) {

    public long needsReview() {
        return waiting.stream()
                .filter(issue -> issue.status() == TriageStatus.NEEDS_REVIEW)
                .count();
    }

    /**
     * The issue a reviewer is offered after deciding on one (P8.7): the least certain undecided issue, since
     * {@code waiting} is sorted that way. Empty when nothing waits.
     */
    public Optional<TriagedIssue> next() {
        return waiting.stream().findFirst();
    }

    public long invalidOutput() {
        return waiting.stream()
                .filter(issue -> issue.status() == TriageStatus.INVALID_OUTPUT)
                .count();
    }
}
