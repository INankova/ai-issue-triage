package io.github.inankova.triage.replies.internal;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.inankova.triage.issues.CommentSnapshot;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/** What counts as the maintainers' answer on a closed issue (DESIGN §10, ROADMAP P7.1). */
class MaintainerAnswerTests {

    private static final String AUTHOR = "example-user-1";

    @Test
    void joinsTheMaintainersCommentsOldestFirst() {
        List<CommentSnapshot> comments = List.of(
                comment(3, "example-user-3", "OWNER", "Fixed in 3.4.1.", "2025-03-03"),
                comment(1, "example-user-2", "MEMBER", "  Can you share a sample?\n", "2025-03-01"),
                comment(2, AUTHOR, "NONE", "Here it is.", "2025-03-02"));

        assertThat(MaintainerAnswer.of(AUTHOR, comments)).hasValue("Can you share a sample?\n\n---\n\nFixed in 3.4.1.");
    }

    @Test
    void leavesOutEveryOtherRole() {
        // COLLABORATOR too: in spring-boot it is only the automation account, whose comments are reminders.
        List<CommentSnapshot> comments = List.of(
                comment(1, "example-user-2", "NONE", "Same here.", "2025-03-01"),
                comment(2, "example-user-3", "CONTRIBUTOR", "Try this.", "2025-03-02"),
                comment(
                        3,
                        "example-user-4",
                        "COLLABORATOR",
                        "Please provide the requested information.",
                        "2025-03-03"));

        assertThat(MaintainerAnswer.of(AUTHOR, comments)).isEmpty();
    }

    @Test
    void leavesOutAMaintainerWhoOpenedTheIssue() {
        // An answer comes from someone other than the person asking.
        List<CommentSnapshot> comments = List.of(comment(1, AUTHOR, "MEMBER", "Done in abc123.", "2025-03-01"));

        assertThat(MaintainerAnswer.of(AUTHOR, comments)).isEmpty();
    }

    @Test
    void leavesOutEmptyComments() {
        List<CommentSnapshot> comments = List.of(
                comment(1, "example-user-2", "MEMBER", null, "2025-03-01"),
                comment(2, "example-user-2", "MEMBER", " \n ", "2025-03-02"));

        assertThat(MaintainerAnswer.of(AUTHOR, comments)).isEmpty();
        assertThat(MaintainerAnswer.of(AUTHOR, List.of())).isEmpty();
    }

    private static CommentSnapshot comment(long id, String login, String association, String body, String date) {
        return new CommentSnapshot(id, login, association, body, Instant.parse(date + "T10:00:00Z"));
    }
}
