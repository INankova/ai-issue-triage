package io.github.inankova.triage.ingestion;

import io.github.inankova.triage.ingestion.internal.GitHubApiException;
import io.github.inankova.triage.ingestion.internal.GitHubClient;
import io.github.inankova.triage.ingestion.internal.GitHubComment;
import io.github.inankova.triage.issues.CommentSnapshot;
import io.github.inankova.triage.issues.Issue;
import io.github.inankova.triage.issues.IssueDiscussionWriter;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Fetches the comments of one issue from GitHub and stores them (ROADMAP P7.1). The knowledge base for suggested
 * replies reads the maintainers' answers from them.
 */
@Service
public class IssueCommentSync {

    private static final Logger log = LoggerFactory.getLogger(IssueCommentSync.class);

    private final GitHubClient github;

    private final IssueDiscussionWriter writer;

    public IssueCommentSync(GitHubClient github, IssueDiscussionWriter writer) {
        this.github = github;
        this.writer = writer;
    }

    /**
     * Fetches every comment of the issue, stores them and returns them, oldest first. Storing the same comments again
     * changes nothing.
     *
     * <p>An issue that was deleted on GitHub (410 Gone), or moved to a repository we can't see (404), has no comments:
     * a build of the knowledge base checks thousands of issues and must not stop at one of them.
     *
     * @throws GitHubApiException for any other error status, after the GitHub client's retries
     */
    public List<CommentSnapshot> syncComments(Issue issue) {
        List<GitHubComment> fetched;
        try {
            fetched = github.fetchComments(issue.getRepo(), issue.getNumber());
        } catch (GitHubApiException e) {
            if (e.status() != HttpStatus.GONE.value() && e.status() != HttpStatus.NOT_FOUND.value()) {
                throw e;
            }
            log.warn(
                    "{}#{} is gone from GitHub (HTTP {}); it has no comments",
                    issue.getRepo(),
                    issue.getNumber(),
                    e.status());
            return List.of();
        }
        List<CommentSnapshot> comments =
                fetched.stream().map(GitHubComment::toSnapshot).toList();
        writer.saveComments(issue.getGithubId(), comments);
        return comments;
    }
}
