package io.github.inankova.triage.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import io.github.inankova.triage.TestcontainersConfiguration;
import io.github.inankova.triage.ingestion.internal.GitHubClient;
import io.github.inankova.triage.ingestion.internal.GitHubProperties;
import io.github.inankova.triage.issues.CommentSnapshot;
import io.github.inankova.triage.issues.Issue;
import io.github.inankova.triage.issues.IssueDiscussionWriter;
import io.github.inankova.triage.issues.IssueRepository;
import io.github.inankova.triage.issues.IssueSnapshot;
import io.github.inankova.triage.issues.IssueState;
import io.github.inankova.triage.issues.IssueWriter;
import io.github.inankova.triage.shared.ResilienceRegistries;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** Fetching and storing the comments of one issue, for the knowledge base (ROADMAP P7.1). */
@DataJpaTest
@Import({TestcontainersConfiguration.class, IssueWriter.class, IssueDiscussionWriter.class})
class IssueCommentSyncTests {

    private static final String REPO = "spring-projects/spring-boot";

    private static final String COMMENTS_OF_101 =
            "https://api.github.com/repos/spring-projects/spring-boot/issues/101/comments?per_page=100";

    private final RestClient.Builder builder = RestClient.builder();

    private final MockRestServiceServer github =
            MockRestServiceServer.bindTo(builder).build();

    private final IssueRepository issues;

    private final JdbcClient jdbc;

    private final IssueCommentSync sync;

    IssueCommentSyncTests(
            @Autowired IssueWriter issueWriter,
            @Autowired IssueRepository issues,
            @Autowired IssueDiscussionWriter discussionWriter,
            @Autowired JdbcClient jdbc) {
        this.issues = issues;
        this.jdbc = jdbc;
        GitHubClient client = new GitHubClient(
                builder,
                new GitHubProperties(URI.create("https://api.github.com"), "test-token"),
                ResilienceRegistries.publishingTo(new SimpleMeterRegistry()));
        this.sync = new IssueCommentSync(client, discussionWriter);
        issueWriter.upsert(new IssueSnapshot(
                9_000_101L,
                REPO,
                101,
                "Startup fails",
                "Body of #101",
                IssueState.CLOSED,
                "completed",
                List.of("type: bug"),
                "example-user-1",
                false,
                "https://github.com/spring-projects/spring-boot/issues/101",
                2,
                Instant.parse("2025-03-01T00:00:00Z"),
                Instant.parse("2025-03-04T00:00:00Z"),
                Instant.parse("2025-03-04T00:00:00Z")));
    }

    @Test
    void storesTheCommentsOfAnIssueAndReturnsThem() {
        github.expect(requestTo(COMMENTS_OF_101)).andRespond(withSuccess("""
                [
                  {"id": 1, "user": {"login": "example-user-1", "type": "User"}, "author_association": "NONE",
                   "body": "Any news?", "created_at": "2025-03-02T10:00:00Z"},
                  {"id": 2, "user": null, "author_association": "MEMBER",
                   "body": "Fixed in 3.4.1.", "created_at": "2025-03-03T10:00:00Z"}
                ]
                """, MediaType.APPLICATION_JSON));

        List<CommentSnapshot> comments = sync.syncComments(issue101());

        // GitHub sends no user for a deleted account; it shows the author as "ghost".
        assertThat(comments)
                .extracting(CommentSnapshot::authorLogin, CommentSnapshot::authorAssociation, CommentSnapshot::body)
                .containsExactly(
                        tuple("example-user-1", "NONE", "Any news?"), tuple("ghost", "MEMBER", "Fixed in 3.4.1."));
        assertThat(jdbc.sql("SELECT count(*) FROM issue_comment")
                        .query(Integer.class)
                        .single())
                .isEqualTo(2);
        github.verify();
    }

    @Test
    void anIssueDeletedOnGitHubHasNoComments() {
        // GitHub answers 410 Gone for a deleted issue (and 404 for one moved where we can't see it). A build of the
        // knowledge base checks thousands of issues and must not stop at one of them.
        github.expect(requestTo(COMMENTS_OF_101))
                .andRespond(withStatus(HttpStatus.GONE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"message\": \"This issue was deleted\"}"));

        assertThat(sync.syncComments(issue101())).isEmpty();
        github.verify();
    }

    private Issue issue101() {
        return issues.findByRepoAndNumber(REPO, 101).orElseThrow();
    }
}
