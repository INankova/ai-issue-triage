package io.github.inankova.triage.triage.internal;

import io.github.inankova.triage.issues.Issue;
import io.github.inankova.triage.issues.IssueJobPayload;
import io.github.inankova.triage.issues.IssueRepository;
import io.github.inankova.triage.issues.IssueState;
import io.github.inankova.triage.issues.IssueTextChanged;
import io.github.inankova.triage.jobs.Job;
import io.github.inankova.triage.jobs.JobHandler;
import io.github.inankova.triage.jobs.JobLogContext;
import io.github.inankova.triage.jobs.JobQueue;
import io.github.inankova.triage.triage.IssueTriage;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * The CLASSIFY step of the pipeline (ROADMAP P6.3): an open issue with new text is queued for classification, and a
 * worker classifies it and saves the result.
 *
 * <p>It doesn't wait for the embedding: the classifier reads only the issue's text, so both run at the same time.
 */
@Component
class ClassifyJob implements JobHandler {

    static final String TYPE = "CLASSIFY";

    private final JobQueue queue;

    private final IssueRepository issues;

    private final IssueTriage triage;

    private final TriageProperties properties;

    ClassifyJob(JobQueue queue, IssueRepository issues, IssueTriage triage, TriageProperties properties) {
        this.queue = queue;
        this.issues = issues;
        this.triage = triage;
        this.properties = properties;
    }

    /**
     * Queues the classification of an open issue. Closed issues are left alone: their labels are the maintainers'
     * answer already. Runs in the upsert's transaction (see {@link IssueTextChanged}).
     */
    @EventListener
    void onIssueTextChanged(IssueTextChanged event) {
        if (event.state() != IssueState.OPEN) {
            return;
        }
        // The prompt version is part of the key: the same text under a new prompt is new work.
        String key = "classify:" + event.issueId() + ":" + event.contentHash() + ":" + properties.promptVersion();
        queue.enqueue(TYPE, new IssueJobPayload(event.issueId()).toJson(), key);
    }

    @Override
    public String type() {
        return TYPE;
    }

    /**
     * Classifies the issue's current text. Safe to run again: {@link IssueTriage} reuses a valid result for the same
     * text and prompt version instead of asking the model again (P3.8).
     */
    @Override
    public void handle(Job job) {
        long issueId = IssueJobPayload.fromJson(job.payload()).issueId();
        Issue issue = issues.findById(issueId)
                .orElseThrow(() -> new IllegalStateException("Issue " + issueId + " isn't stored"));
        JobLogContext.putIssue(issue.getRepo(), issue.getNumber());
        triage.triage(issue.getRepo(), issue.getNumber());
    }
}
