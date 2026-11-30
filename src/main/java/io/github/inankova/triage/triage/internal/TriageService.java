package io.github.inankova.triage.triage.internal;

import io.github.inankova.triage.issues.Issue;
import io.github.inankova.triage.issues.IssueRepository;
import io.github.inankova.triage.triage.IssueTriage;
import io.github.inankova.triage.triage.SavedTriage;
import io.github.inankova.triage.triage.TriageClassifier;
import io.github.inankova.triage.triage.TriageOutcome;
import io.github.inankova.triage.triage.TriageStatus;
import java.time.Clock;
import org.springframework.stereotype.Component;

/**
 * The triage of one issue from start to end: read it, classify it, route it by confidence, save the outcome (ROADMAP
 * P3.4, P3.5).
 *
 * <p>There is deliberately no {@code @Transactional} here. A model call takes many seconds on a CPU, and holding a
 * database transaction (and its connection) open that long would block others. Reading the issue and saving the result
 * are each short on their own.
 */
@Component
class TriageService implements IssueTriage {

    private final IssueRepository issues;

    private final TriageClassifier classifier;

    private final ConfidenceRouter router;

    private final TriageResultWriter writer;

    private final Clock clock;

    TriageService(
            IssueRepository issues,
            TriageClassifier classifier,
            ConfidenceRouter router,
            TriageResultWriter writer,
            Clock clock) {
        this.issues = issues;
        this.classifier = classifier;
        this.router = router;
        this.writer = writer;
        this.clock = clock;
    }

    @Override
    public SavedTriage triage(String repo, int number) {
        Issue issue = issues.findByRepoAndNumber(repo, number)
                .orElseThrow(() -> new IllegalArgumentException("Issue not stored: " + repo + "#" + number));
        TriageOutcome outcome = classifier.classify(issue.getTitle(), issue.getBody());
        TriageStatus status = router.route(outcome);
        long id = writer.save(issue.getId(), outcome, status, clock.instant());
        return new SavedTriage(id, issue.getId(), status, outcome);
    }
}
