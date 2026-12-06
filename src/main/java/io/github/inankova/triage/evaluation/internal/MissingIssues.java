package io.github.inankova.triage.evaluation.internal;

import io.github.inankova.triage.ingestion.IssueSync;
import io.github.inankova.triage.issues.Issue;
import io.github.inankova.triage.issues.IssueRepository;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Fetches from GitHub the dataset issues that aren't in the database yet ({@code --eval.fetch-missing}, ROADMAP P8.5).
 * The eval in GitHub Actions starts with an empty database, and issue text never goes into git, so it reads the issues
 * it needs from GitHub first: one request per issue, through the same {@link IssueSync} a webhook uses.
 */
class MissingIssues {

    private final IssueRepository issues;

    private final IssueSync sync;

    MissingIssues(IssueRepository issues, IssueSync sync) {
        this.issues = issues;
        this.sync = sync;
    }

    /**
     * @return how many issues were fetched
     * @throws IllegalStateException if a number is a pull request: the datasets hold issues only
     */
    int fetch(String repo, List<Integer> numbers) {
        Set<Integer> stored = issues.findByRepoAndNumberIn(repo, numbers).stream()
                .map(Issue::getNumber)
                .collect(Collectors.toSet());
        List<Integer> missing =
                numbers.stream().filter(number -> !stored.contains(number)).toList();
        for (int number : missing) {
            if (!sync.syncIssue(repo, number)) {
                throw new IllegalStateException("Dataset entry #" + number + " is a pull request, not an issue");
            }
        }
        return missing.size();
    }
}
