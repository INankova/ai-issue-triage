package io.github.inankova.triage.triage.internal;

import io.github.inankova.triage.issues.Issue;
import io.github.inankova.triage.issues.IssueRepository;
import io.github.inankova.triage.triage.IssueTriage;
import io.github.inankova.triage.triage.SavedTriage;
import io.github.inankova.triage.triage.TriageClassifier;
import io.github.inankova.triage.triage.TriageOutcome;
import io.github.inankova.triage.triage.TriageStatus;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Clock;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * The triage of one issue from start to end: read it, classify it, route it by confidence, save the outcome (ROADMAP
 * P3.4, P3.5).
 *
 * <p>An issue whose title and body haven't changed since a valid result with the same prompt version gets that result
 * back without a model call (P3.8): re-importing issues costs neither time nor money. The issue's content hash tells
 * whether the text changed; labels and comments don't count, because the model never reads them.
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

    private final TriageResultReader reader;

    private final TriageResultWriter writer;

    private final Clock clock;

    private final MeterRegistry meters;

    TriageService(
            IssueRepository issues,
            TriageClassifier classifier,
            ConfidenceRouter router,
            TriageResultReader reader,
            TriageResultWriter writer,
            Clock clock,
            MeterRegistry meters) {
        this.issues = issues;
        this.classifier = classifier;
        this.router = router;
        this.reader = reader;
        this.writer = writer;
        this.clock = clock;
        this.meters = meters;
    }

    @Override
    public SavedTriage triage(String repo, int number) {
        Issue issue = issues.findByRepoAndNumber(repo, number)
                .orElseThrow(() -> new IllegalArgumentException("Issue not stored: " + repo + "#" + number));
        Optional<SavedTriage> reusable =
                reader.findReusable(issue.getId(), issue.getContentHash(), classifier.promptVersion());
        if (reusable.isPresent()) {
            return reusable.get(); // no model call, so nothing to time
        }
        // triage.duration (DESIGN §15, P8.1): from the model call to the saved result, by the status it got, or ERROR
        // when the call failed. The tag is only known at the end, so the time is taken with a sample.
        Timer.Sample sample = Timer.start(meters);
        String result = "ERROR";
        try {
            TriageOutcome outcome = classifier.classify(issue.getTitle(), issue.getBody());
            TriageStatus status = router.route(outcome);
            result = status.name();
            long id = writer.save(issue.getId(), issue.getContentHash(), outcome, status, clock.instant());
            return new SavedTriage(id, issue.getId(), status, outcome, false);
        } finally {
            sample.stop(Timer.builder("triage.duration")
                    .description("Time to classify one issue and save the result, by the status it got")
                    .tag("status", result)
                    .register(meters));
        }
    }
}
