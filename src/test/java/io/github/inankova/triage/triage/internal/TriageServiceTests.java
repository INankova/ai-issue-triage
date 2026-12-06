package io.github.inankova.triage.triage.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

import io.github.inankova.triage.issues.Issue;
import io.github.inankova.triage.issues.IssueRepository;
import io.github.inankova.triage.triage.SavedTriage;
import io.github.inankova.triage.triage.TriageClassifier;
import io.github.inankova.triage.triage.TriageOutcome;
import io.github.inankova.triage.triage.TriageStatus;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The {@code triage.duration} timer of a classification (DESIGN §15, ROADMAP P8.1). No database: its parts are mocked. */
class TriageServiceTests {

    private static final String REPO = "spring-projects/spring-boot";

    private final IssueRepository issues = mock(IssueRepository.class);

    private final TriageClassifier classifier = mock(TriageClassifier.class);

    private final TriageResultReader reader = mock(TriageResultReader.class);

    private final TriageResultWriter writer = mock(TriageResultWriter.class);

    private final MeterRegistry meters = new SimpleMeterRegistry();

    private final TriageService service = new TriageService(
            issues,
            classifier,
            new ConfidenceRouter(new TriageProperties("v1", null, null)),
            reader,
            writer,
            Clock.fixed(Instant.parse("2026-12-05T10:00:00Z"), ZoneOffset.UTC),
            meters);

    @BeforeEach
    void storeIssue7() {
        Issue issue = mock(Issue.class);
        given(issue.getId()).willReturn(7L);
        given(issue.getContentHash()).willReturn("abc123");
        given(issue.getTitle()).willReturn("Startup fails");
        given(issue.getBody()).willReturn("The app no longer starts.");
        given(issues.findByRepoAndNumber(REPO, 7)).willReturn(Optional.of(issue));
        given(classifier.promptVersion()).willReturn("v1");
    }

    @Test
    void timesEachClassificationByTheStatusItGot() {
        given(reader.findReusable(7, "abc123", "v1")).willReturn(Optional.empty());
        given(classifier.classify(anyString(), anyString()))
                .willReturn(new TriageOutcome.InvalidOutput("not JSON", 1, "llama3.2", "v1", 2));

        service.triage(REPO, 7);

        assertThat(timed("INVALID_OUTPUT")).isEqualTo(1);
    }

    @Test
    void timesAFailedModelCallAsError() {
        given(reader.findReusable(7, "abc123", "v1")).willReturn(Optional.empty());
        given(classifier.classify(anyString(), anyString())).willThrow(new IllegalStateException("Ollama is down"));

        assertThatThrownBy(() -> service.triage(REPO, 7)).isInstanceOf(IllegalStateException.class);

        assertThat(timed("ERROR")).isEqualTo(1);
    }

    @Test
    void doesNotTimeAReusedResult() {
        SavedTriage saved = new SavedTriage(3, 7, TriageStatus.NEEDS_REVIEW, null, true);
        given(reader.findReusable(7, "abc123", "v1")).willReturn(Optional.of(saved));

        assertThat(service.triage(REPO, 7)).isSameAs(saved);

        // No model call happened, so there is nothing to time.
        then(classifier).should(never()).classify(anyString(), anyString());
        then(writer).should(never()).save(anyLong(), anyString(), any(), any(), any());
        assertThat(meters.find("triage.duration").timer()).isNull();
    }

    private long timed(String status) {
        return meters.get("triage.duration").tag("status", status).timer().count();
    }
}
