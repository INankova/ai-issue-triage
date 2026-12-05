package io.github.inankova.triage.similarity.internal;

import io.github.inankova.triage.issues.Issue;
import io.github.inankova.triage.issues.IssueJobPayload;
import io.github.inankova.triage.issues.IssueRepository;
import io.github.inankova.triage.issues.IssueState;
import io.github.inankova.triage.issues.IssueTextChanged;
import io.github.inankova.triage.jobs.Job;
import io.github.inankova.triage.jobs.JobHandler;
import io.github.inankova.triage.jobs.JobLogContext;
import io.github.inankova.triage.jobs.JobQueue;
import io.github.inankova.triage.similarity.IssueEmbeddings;
import java.util.List;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * The EMBED step of the pipeline (ROADMAP P6.3): every issue with new text is queued for embedding, and once an open
 * issue is embedded, its duplicate check is queued, because that check searches with the new vector.
 */
@Component
class EmbedJob implements JobHandler {

    static final String TYPE = "EMBED";

    private final JobQueue queue;

    private final IssueRepository issues;

    private final IssueEmbeddingStore store;

    private final IssueEmbeddings embeddings;

    private final DuplicateProperties duplicates;

    EmbedJob(
            JobQueue queue,
            IssueRepository issues,
            IssueEmbeddingStore store,
            IssueEmbeddings embeddings,
            DuplicateProperties duplicates) {
        this.queue = queue;
        this.issues = issues;
        this.store = store;
        this.embeddings = embeddings;
        this.duplicates = duplicates;
    }

    /**
     * Queues the embedding of an issue, closed ones too: they are what the similar-issues search and the duplicate check
     * look through. Runs in the upsert's transaction (see {@link IssueTextChanged}).
     */
    @EventListener
    void onIssueTextChanged(IssueTextChanged event) {
        String key = "embed:" + event.issueId() + ":" + event.contentHash();
        queue.enqueue(TYPE, new IssueJobPayload(event.issueId()).toJson(), key);
    }

    @Override
    public String type() {
        return TYPE;
    }

    /**
     * Embeds the issue's current text, then queues the duplicate check of an open issue. Safe to run again: when the
     * stored vector is from the current text already, the model isn't asked, and the check's key queues it only once.
     */
    @Override
    public void handle(Job job) {
        long issueId = IssueJobPayload.fromJson(job.payload()).issueId();
        Issue issue = issues.findById(issueId)
                .orElseThrow(() -> new IllegalStateException("Issue " + issueId + " isn't stored"));
        JobLogContext.putIssue(issue.getRepo(), issue.getNumber());
        boolean embeddedAlready = store.find(issueId)
                .filter(stored -> stored.contentHash().equals(issue.getContentHash()))
                .isPresent();
        if (!embeddedAlready) {
            embeddings.embed(List.of(issue));
        }
        if (issue.getState() == IssueState.OPEN) {
            queue.enqueue(
                    DuplicateCheckJob.TYPE,
                    new IssueJobPayload(issueId).toJson(),
                    DuplicateCheckJob.key(issueId, issue.getContentHash(), duplicates.promptVersion()));
        }
    }
}
