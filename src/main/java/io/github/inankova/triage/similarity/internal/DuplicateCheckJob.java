package io.github.inankova.triage.similarity.internal;

import io.github.inankova.triage.issues.Issue;
import io.github.inankova.triage.issues.IssueJobPayload;
import io.github.inankova.triage.issues.IssueRepository;
import io.github.inankova.triage.jobs.Job;
import io.github.inankova.triage.jobs.JobHandler;
import io.github.inankova.triage.jobs.JobLogContext;
import io.github.inankova.triage.similarity.DuplicateDetector;
import org.springframework.stereotype.Component;

/**
 * The DUPLICATE_CHECK step of the pipeline (ROADMAP P6.3): {@link EmbedJob} queues it for an open issue once its vector
 * is stored, and a worker runs the duplicate check. The verdict is a suggestion for a reviewer; nothing is closed.
 */
@Component
class DuplicateCheckJob implements JobHandler {

    static final String TYPE = "DUPLICATE_CHECK";

    private final IssueRepository issues;

    private final DuplicateDetector detector;

    DuplicateCheckJob(IssueRepository issues, DuplicateDetector detector) {
        this.issues = issues;
        this.detector = detector;
    }

    /** The idempotency key: the same text under the same prompt is checked once; a new prompt version checks again. */
    static String key(long issueId, String contentHash, String promptVersion) {
        return "duplicate-check:" + issueId + ":" + contentHash + ":" + promptVersion;
    }

    @Override
    public String type() {
        return TYPE;
    }

    /**
     * Checks the issue and stores the verdict. If a worker stops after storing it but before the job is marked done, the
     * job runs again and stores a second verdict for the same text, so whatever shows the verdicts (P7) should take the
     * newest.
     */
    @Override
    public void handle(Job job) {
        long issueId = IssueJobPayload.fromJson(job.payload()).issueId();
        Issue issue = issues.findById(issueId)
                .orElseThrow(() -> new IllegalStateException("Issue " + issueId + " isn't stored"));
        JobLogContext.putIssue(issue.getRepo(), issue.getNumber());
        detector.check(issue.getRepo(), issue.getNumber());
    }
}
