package io.github.inankova.triage.triage.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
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
import io.github.inankova.triage.jobs.JobLogContext;
import io.github.inankova.triage.jobs.JobQueue;
import io.github.inankova.triage.triage.IssueTriage;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

/** The CLASSIFY job of the pipeline (ROADMAP P6.3): when it is queued, and what it runs. */
@DataJpaTest
@Import({TestcontainersConfiguration.class, IssueWriter.class})
class ClassifyJobTests {

    private static final String REPO = "spring-projects/spring-boot";

    private final IssueWriter issueWriter;

    private final JobQueue queue = mock(JobQueue.class);

    private final IssueTriage triage = mock(IssueTriage.class);

    private final ClassifyJob job;

    ClassifyJobTests(@Autowired IssueWriter issueWriter, @Autowired IssueRepository issues) {
        this.issueWriter = issueWriter;
        this.job = new ClassifyJob(queue, issues, triage, new TriageProperties("v1", null, null));
    }

    @Test
    void queuesAClassificationWhenAnOpenIssuesTextChanges() {
        job.onIssueTextChanged(new IssueTextChanged(7, "abc123", IssueState.OPEN));

        // The prompt version is in the key: the same text under a new prompt is new work.
        then(queue).should().enqueue("CLASSIFY", "{\"issueId\":7}", "classify:7:abc123:v1");
    }

    @Test
    void leavesClosedIssuesAlone() {
        // Their labels are the maintainers' answer already; the eval classifies them on its own when asked (P3.6).
        job.onIssueTextChanged(new IssueTextChanged(7, "abc123", IssueState.CLOSED));

        then(queue).should(never()).enqueue(anyString(), anyString(), anyString());
    }

    @Test
    void classifiesTheIssueOfThePayload() throws Exception {
        UpsertedIssue issue = issueWriter.upsert(snapshot(101));

        job.handle(new Job(1, "CLASSIFY", new IssueJobPayload(issue.id()).toJson(), 1, 5));

        then(triage).should().triage(REPO, 101);
    }

    @Test
    void putsTheIssueIntoTheLoggingContextBeforeClassifying() throws Exception {
        UpsertedIssue issue = issueWriter.upsert(snapshot(102));
        AtomicReference<String> seen = new AtomicReference<>();
        given(triage.triage(REPO, 102)).willAnswer(call -> {
            seen.set(MDC.get(JobLogContext.ISSUE)); // what the log lines of the classification carry
            return null;
        });

        try {
            job.handle(new Job(1, "CLASSIFY", new IssueJobPayload(issue.id()).toJson(), 1, 5));
        } finally {
            MDC.clear(); // in the app the workers do this after each job
        }

        assertThat(seen).hasValue(REPO + "#102");
    }

    static IssueSnapshot snapshot(int number) {
        return new IssueSnapshot(
                9_000_000L + number,
                REPO,
                number,
                "Startup fails after upgrade",
                "The app no longer starts.",
                IssueState.OPEN,
                null,
                List.of(),
                "example-user-1",
                false,
                "https://github.com/" + REPO + "/issues/" + number,
                0,
                Instant.parse("2025-03-01T10:15:30Z"),
                Instant.parse("2025-03-01T10:15:30Z"),
                null);
    }
}
