package io.github.inankova.triage.similarity.internal;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

import io.github.inankova.triage.TestcontainersConfiguration;
import io.github.inankova.triage.issues.IssueJobPayload;
import io.github.inankova.triage.issues.IssueRepository;
import io.github.inankova.triage.issues.IssueSnapshot;
import io.github.inankova.triage.issues.IssueState;
import io.github.inankova.triage.issues.IssueTextChanged;
import io.github.inankova.triage.issues.IssueWriter;
import io.github.inankova.triage.issues.UpsertedIssue;
import io.github.inankova.triage.jobs.Job;
import io.github.inankova.triage.jobs.JobQueue;
import io.github.inankova.triage.similarity.DuplicateDetector;
import io.github.inankova.triage.similarity.IssueEmbeddings;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/** The EMBED and DUPLICATE_CHECK jobs of the pipeline (ROADMAP P6.3): when they are queued, and what they run. */
@DataJpaTest
@Import({TestcontainersConfiguration.class, IssueWriter.class})
class PipelineJobsTests {

    private static final String REPO = "spring-projects/spring-boot";

    private static final Instant NOW = Instant.parse("2026-12-04T09:00:00Z");

    private final IssueWriter issueWriter;

    private final IssueEmbeddingStore store;

    private final JobQueue queue = mock(JobQueue.class);

    private final IssueEmbeddings embeddings = mock(IssueEmbeddings.class);

    private final DuplicateDetector detector = mock(DuplicateDetector.class);

    private final EmbedJob embedJob;

    private final DuplicateCheckJob duplicateCheckJob;

    PipelineJobsTests(
            @Autowired IssueWriter issueWriter, @Autowired IssueRepository issues, @Autowired JdbcClient jdbc) {
        this.issueWriter = issueWriter;
        this.store = new IssueEmbeddingStore(jdbc);
        this.embedJob = new EmbedJob(queue, issues, store, embeddings, new DuplicateProperties("v1"));
        this.duplicateCheckJob = new DuplicateCheckJob(issues, detector);
    }

    @Test
    void queuesAnEmbeddingForEveryIssueWhoseTextChanges() {
        // Closed issues too: they are what the similar-issues search and the duplicate check look through.
        embedJob.onIssueTextChanged(new IssueTextChanged(7, "abc123", IssueState.CLOSED));

        then(queue).should().enqueue("EMBED", "{\"issueId\":7}", "embed:7:abc123");
    }

    @Test
    void embedsAnOpenIssueAndThenQueuesItsDuplicateCheck() throws Exception {
        UpsertedIssue issue = issueWriter.upsert(snapshot(101, IssueState.OPEN));

        embedJob.handle(job("EMBED", issue));

        then(embeddings).should().embed(any());
        then(queue)
                .should()
                .enqueue(
                        "DUPLICATE_CHECK",
                        "{\"issueId\":" + issue.id() + "}",
                        "duplicate-check:" + issue.id() + ":" + issue.contentHash() + ":v1");
    }

    @Test
    void skipsTheModelWhenTheStoredEmbeddingIsFromTheCurrentText() throws Exception {
        // A job can run twice (P6.1): this one may have embedded already and then stopped before it was marked done.
        UpsertedIssue issue = issueWriter.upsert(snapshot(101, IssueState.OPEN));
        store.save(issue.id(), "all-MiniLM-L6-v2", issue.contentHash(), vector(), NOW);

        embedJob.handle(job("EMBED", issue));

        then(embeddings).should(never()).embed(any());
        then(queue).should().enqueue(anyString(), anyString(), anyString()); // the duplicate check, as above
    }

    @Test
    void doesntCheckAClosedIssueForDuplicates() throws Exception {
        UpsertedIssue issue = issueWriter.upsert(snapshot(101, IssueState.CLOSED));

        embedJob.handle(job("EMBED", issue));

        then(embeddings).should().embed(any());
        then(queue).should(never()).enqueue(anyString(), anyString(), anyString());
    }

    @Test
    void checksTheIssueOfThePayloadForDuplicates() throws Exception {
        UpsertedIssue issue = issueWriter.upsert(snapshot(101, IssueState.OPEN));

        duplicateCheckJob.handle(job("DUPLICATE_CHECK", issue));

        then(detector).should().check(REPO, 101);
    }

    private static Job job(String type, UpsertedIssue issue) {
        return new Job(1, type, new IssueJobPayload(issue.id()).toJson(), 1, 5);
    }

    private static float[] vector() {
        float[] vector = new float[384];
        Arrays.fill(vector, 0.05f);
        return vector;
    }

    private static IssueSnapshot snapshot(int number, IssueState state) {
        return new IssueSnapshot(
                9_000_000L + number,
                REPO,
                number,
                "Startup fails after upgrade",
                "The app no longer starts.",
                state,
                null,
                List.of(),
                "example-user-1",
                false,
                "https://github.com/" + REPO + "/issues/" + number,
                0,
                Instant.parse("2025-03-01T10:15:30Z"),
                Instant.parse("2025-03-01T10:15:30Z"),
                state == IssueState.CLOSED ? Instant.parse("2025-03-02T10:15:30Z") : null);
    }
}
