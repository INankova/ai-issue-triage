package io.github.inankova.triage.replies.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import io.github.inankova.triage.TestcontainersConfiguration;
import io.github.inankova.triage.ingestion.IssueCommentSync;
import io.github.inankova.triage.ingestion.internal.GitHubClient;
import io.github.inankova.triage.ingestion.internal.GitHubProperties;
import io.github.inankova.triage.issues.IssueDiscussionWriter;
import io.github.inankova.triage.issues.IssueRepository;
import io.github.inankova.triage.issues.IssueSnapshot;
import io.github.inankova.triage.issues.IssueState;
import io.github.inankova.triage.issues.IssueWriter;
import io.github.inankova.triage.shared.ResilienceRegistries;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * Building the knowledge base (ROADMAP P7.1): fetch the comments of closed issues and store what the maintainers
 * answered. Every request the test doesn't expect fails it, so the tests also prove which issues cost no request.
 */
@DataJpaTest
@Import({TestcontainersConfiguration.class, IssueWriter.class, IssueDiscussionWriter.class})
class KnowledgeBaseBuilderTests {

    private static final String REPO = "spring-projects/spring-boot";

    private static final String ISSUES = "https://api.github.com/repos/spring-projects/spring-boot/issues/";

    private static final Instant NOW = Instant.parse("2026-12-05T12:00:00Z");

    /** The question on #101 and a maintainer's answer. */
    private static final String ANSWERED = """
            [
              {"id": 1, "user": {"login": "example-user-1", "type": "User"}, "author_association": "NONE",
               "body": "Any news?", "created_at": "2025-03-02T10:00:00Z"},
              {"id": 2, "user": {"login": "example-user-2", "type": "User"}, "author_association": "MEMBER",
               "body": "Set spring.main.lazy-initialization to false.", "created_at": "2025-03-03T10:00:00Z"}
            ]
            """;

    /** Only other users on #102: no maintainer answered. */
    private static final String UNANSWERED = """
            [
              {"id": 3, "user": {"login": "example-user-3", "type": "User"}, "author_association": "CONTRIBUTOR",
               "body": "Same here.", "created_at": "2025-03-02T10:00:00Z"}
            ]
            """;

    private final RestClient.Builder builder = RestClient.builder();

    private final MockRestServiceServer github =
            MockRestServiceServer.bindTo(builder).build();

    private final IssueWriter issueWriter;

    private final JdbcClient jdbc;

    private final KnowledgeBaseBuilder knowledge;

    KnowledgeBaseBuilderTests(
            @Autowired IssueWriter issueWriter,
            @Autowired IssueRepository issues,
            @Autowired IssueDiscussionWriter discussionWriter,
            @Autowired JdbcClient jdbc) {
        this.issueWriter = issueWriter;
        this.jdbc = jdbc;
        GitHubClient client = new GitHubClient(
                builder,
                new GitHubProperties(URI.create("https://api.github.com"), "test-token"),
                ResilienceRegistries.publishingTo(new SimpleMeterRegistry()));
        this.knowledge = new KnowledgeBaseBuilder(
                issues,
                new IssueCommentSync(client, discussionWriter),
                new KnowledgeSourceStore(jdbc),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void storesWhatTheMaintainersAnsweredAndLeavesOutTheRest() {
        closed(101, List.of("type: bug"), 2, "2025-03-04");
        closed(102, List.of("status: invalid"), 1, "2025-03-04");
        closed(103, List.of("type: dependency-upgrade"), 1, "2025-03-04"); // left out by the rules: no request
        closed(104, List.of("type: bug"), 0, "2025-03-04"); // no comments: no request, no row
        open(105, 3); // still open: no request, no row
        // Newest first: #102, then #101.
        expectComments(102, UNANSWERED);
        expectComments(101, ANSWERED);

        KnowledgeBaseBuilder.Result result = knowledge.build(REPO, Integer.MAX_VALUE);

        assertThat(result).isEqualTo(new KnowledgeBaseBuilder.Result(2, 1, 1));
        assertThat(storedAnswers())
                .containsExactly(
                        "#101: Set spring.main.lazy-initialization to false.",
                        "#102: (no answer)",
                        "#103: (no answer)");
        github.verify();
    }

    @Test
    void checksAnIssueAgainOnlyAfterItChanged() {
        closed(101, List.of("type: bug"), 2, "2025-03-04");
        expectComments(101, ANSWERED);
        knowledge.build(REPO, Integer.MAX_VALUE);

        KnowledgeBaseBuilder.Result unchanged = knowledge.build(REPO, Integer.MAX_VALUE);

        assertThat(unchanged).isEqualTo(new KnowledgeBaseBuilder.Result(0, 0, 0));
        github.verify();

        // A new comment on GitHub moves the issue's updated_at past the last check, and the next sync stores that.
        closed(101, List.of("type: bug"), 3, "2026-12-06");
        github.reset();
        expectComments(101, ANSWERED);

        assertThat(knowledge.build(REPO, Integer.MAX_VALUE)).isEqualTo(new KnowledgeBaseBuilder.Result(1, 0, 1));
        github.verify();
    }

    @Test
    void storesAnAnswerWithANulCharacterWithoutIt() {
        // GitHub sends U+0000 as the JSON escape \u0000; PostgreSQL's text type can't store the character.
        closed(101, List.of("type: bug"), 1, "2025-03-04");
        expectComments(101, """
                [
                  {"id": 2, "user": {"login": "example-user-2", "type": "User"}, "author_association": "MEMBER",
                   "body": "Output:\\u0000 done", "created_at": "2025-03-03T10:00:00Z"}
                ]
                """);

        knowledge.build(REPO, Integer.MAX_VALUE);

        assertThat(storedAnswers()).containsExactly("#101: Output: done");
        github.verify();
    }

    @Test
    void checksNoMoreIssuesThanTheLimit() {
        closed(101, List.of("type: bug"), 2, "2025-03-04");
        closed(102, List.of("status: invalid"), 1, "2025-03-04");
        expectComments(102, UNANSWERED);

        assertThat(knowledge.build(REPO, 1)).isEqualTo(new KnowledgeBaseBuilder.Result(1, 0, 0));
        github.verify(); // #101 waits for the next run
    }

    private void expectComments(int number, String json) {
        github.expect(requestTo(ISSUES + number + "/comments?per_page=100"))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
    }

    /** {@code #number: answer} for every checked issue, lowest number first. */
    private List<String> storedAnswers() {
        return jdbc.sql("""
                        SELECT '#' || i.number || ': ' || coalesce(source.answer, '(no answer)')
                        FROM knowledge_source source
                        JOIN issue i ON i.id = source.issue_id
                        ORDER BY i.number
                        """).query(String.class).list();
    }

    private void closed(int number, List<String> labels, int commentsCount, String updatedOn) {
        Instant updated = Instant.parse(updatedOn + "T00:00:00Z");
        upsert(number, IssueState.CLOSED, labels, commentsCount, updated, updated);
    }

    private void open(int number, int commentsCount) {
        upsert(number, IssueState.OPEN, List.of(), commentsCount, Instant.parse("2025-03-04T00:00:00Z"), null);
    }

    private void upsert(
            int number, IssueState state, List<String> labels, int commentsCount, Instant updatedAt, Instant closedAt) {
        issueWriter.upsert(new IssueSnapshot(
                9_000_000L + number,
                REPO,
                number,
                "Issue #" + number,
                "Body of #" + number,
                state,
                state == IssueState.CLOSED ? "completed" : null,
                labels,
                "example-user-1",
                false,
                "https://github.com/spring-projects/spring-boot/issues/" + number,
                commentsCount,
                Instant.parse("2025-03-01T00:00:00Z"),
                updatedAt,
                closedAt));
    }
}
