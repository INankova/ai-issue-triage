package io.github.inankova.triage.issues;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.inankova.triage.TestcontainersConfiguration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

/** Reading the comments that P1.6 stored, for the duplicate pairs (ROADMAP P2.4). */
@DataJpaTest
@Import({TestcontainersConfiguration.class, IssueWriter.class, IssueDiscussionWriter.class})
class IssueCommentRepositoryTests {

    private final IssueWriter issueWriter;

    private final IssueDiscussionWriter discussionWriter;

    private final IssueRepository issues;

    private final IssueCommentRepository comments;

    IssueCommentRepositoryTests(
            @Autowired IssueWriter issueWriter,
            @Autowired IssueDiscussionWriter discussionWriter,
            @Autowired IssueRepository issues,
            @Autowired IssueCommentRepository comments) {
        this.issueWriter = issueWriter;
        this.discussionWriter = discussionWriter;
        this.issues = issues;
        this.comments = comments;
    }

    @Test
    void readsTheCommentsOfAnIssueOldestFirst() {
        issueWriter.upsert(new IssueSnapshot(
                9_000_101L,
                "spring-projects/spring-boot",
                101,
                "Startup fails",
                null,
                IssueState.CLOSED,
                "duplicate",
                List.of("status: duplicate"),
                "example-user-1",
                false,
                "https://github.com/spring-projects/spring-boot/issues/101",
                2,
                Instant.parse("2025-03-01T00:00:00Z"),
                Instant.parse("2025-03-04T00:00:00Z"),
                Instant.parse("2025-03-04T00:00:00Z")));
        discussionWriter.saveComments(
                9_000_101L,
                List.of(
                        new CommentSnapshot(2, "example-user-2", "MEMBER", "Duplicate of #99", at("2025-03-03")),
                        new CommentSnapshot(1, "example-user-1", "NONE", "Any news?", at("2025-03-02"))));
        Long issueId = issues.findByRepoAndNumber("spring-projects/spring-boot", 101)
                .orElseThrow()
                .getId();

        List<IssueComment> found = comments.findByIssueIdOrderByCreatedAtAsc(issueId);

        assertThat(found).extracting(IssueComment::getBody).containsExactly("Any news?", "Duplicate of #99");
        assertThat(found).extracting(IssueComment::getAuthorAssociation).containsExactly("NONE", "MEMBER");
    }

    private static Instant at(String date) {
        return Instant.parse(date + "T00:00:00Z");
    }
}
