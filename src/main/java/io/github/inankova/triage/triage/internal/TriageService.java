package io.github.inankova.triage.triage.internal;

import io.github.inankova.triage.issues.Issue;
import io.github.inankova.triage.issues.IssueRepository;
import io.github.inankova.triage.triage.IssueTriage;
import io.github.inankova.triage.triage.SavedTriage;
import io.github.inankova.triage.triage.TriageClassifier;
import io.github.inankova.triage.triage.TriageOutcome;
import io.github.inankova.triage.triage.TriageOutcome.InvalidOutput;
import io.github.inankova.triage.triage.TriageOutcome.Valid;
import io.github.inankova.triage.triage.TriageStatus;
import java.time.Clock;
import org.springframework.stereotype.Component;

/**
 * The triage of one issue from start to end: read it, classify it, save the outcome (ROADMAP P3.4).
 *
 * <p>There is deliberately no {@code @Transactional} here. A model call takes many seconds on a CPU, and holding a
 * database transaction (and its connection) open that long would block others. Reading the issue and saving the result
 * are each short on their own.
 */
@Component
class TriageService implements IssueTriage {

    private final IssueRepository issues;

    private final TriageClassifier classifier;

    private final TriageResultWriter writer;

    private final Clock clock;

    TriageService(IssueRepository issues, TriageClassifier classifier, TriageResultWriter writer, Clock clock) {
        this.issues = issues;
        this.classifier = classifier;
        this.writer = writer;
        this.clock = clock;
    }

    @Override
    public SavedTriage triage(String repo, int number) {
        Issue issue = issues.findByRepoAndNumber(repo, number)
                .orElseThrow(() -> new IllegalArgumentException("Issue not stored: " + repo + "#" + number));
        TriageOutcome outcome = classifier.classify(issue.getTitle(), issue.getBody());
        TriageStatus status = switch (outcome) {
            case Valid valid -> TriageStatus.NEEDS_REVIEW; // P3.5 auto-accepts confident results
            case InvalidOutput invalid -> TriageStatus.INVALID_OUTPUT;
        };
        long id = writer.save(issue.getId(), outcome, status, clock.instant());
        return new SavedTriage(id, issue.getId(), status, outcome);
    }
}
