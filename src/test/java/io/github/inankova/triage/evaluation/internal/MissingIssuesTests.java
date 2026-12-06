package io.github.inankova.triage.evaluation.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import io.github.inankova.triage.ingestion.IssueSync;
import io.github.inankova.triage.issues.Issue;
import io.github.inankova.triage.issues.IssueRepository;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Fetching the dataset issues that aren't stored yet, for the eval in GitHub Actions (ROADMAP P8.5). */
class MissingIssuesTests {

    private static final String REPO = "spring-projects/spring-boot";

    private final IssueRepository issues = mock(IssueRepository.class);

    private final IssueSync sync = mock(IssueSync.class);

    private final MissingIssues missing = new MissingIssues(issues, sync);

    @Test
    void fetchesOnlyTheIssuesThatAreNotStored() {
        List<Integer> numbers = List.of(101, 102, 103);
        List<Issue> found = List.of(stored(101)); // before given(...): Mockito can't stub two mocks at once
        given(issues.findByRepoAndNumberIn(REPO, numbers)).willReturn(found);
        given(sync.syncIssue(anyString(), anyInt())).willReturn(true);

        int fetched = missing.fetch(REPO, numbers);

        assertThat(fetched).isEqualTo(2);
        verify(sync).syncIssue(REPO, 102);
        verify(sync).syncIssue(REPO, 103);
        verify(sync, never()).syncIssue(REPO, 101);
    }

    @Test
    void fetchesNothingWhenEveryIssueIsStored() {
        List<Integer> numbers = List.of(101, 102);
        List<Issue> found = List.of(stored(101), stored(102));
        given(issues.findByRepoAndNumberIn(REPO, numbers)).willReturn(found);

        assertThat(missing.fetch(REPO, numbers)).isZero();
        verify(sync, never()).syncIssue(anyString(), anyInt());
    }

    @Test
    void refusesANumberThatIsAPullRequest() {
        // The datasets hold issues only, so a pull request means the dataset or the number is wrong.
        List<Integer> numbers = List.of(104);
        given(issues.findByRepoAndNumberIn(REPO, numbers)).willReturn(List.of());
        given(sync.syncIssue(REPO, 104)).willReturn(false);

        assertThatIllegalStateException()
                .isThrownBy(() -> missing.fetch(REPO, numbers))
                .withMessageContaining("#104");
    }

    private static Issue stored(int number) {
        Issue issue = mock(Issue.class);
        given(issue.getNumber()).willReturn(number);
        return issue;
    }
}
