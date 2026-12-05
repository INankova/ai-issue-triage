package io.github.inankova.triage.replies.internal;

import io.github.inankova.triage.issues.CommentSnapshot;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * What the maintainers answered on an issue: the text of one knowledge source (DESIGN §10, ROADMAP P7.1).
 *
 * <ul>
 *   <li>Only comments by {@code MEMBER}s and {@code OWNER}s count. {@code COLLABORATOR} is left out: in spring-boot the
 *       only one is the automation account, and its comments are reminders, not answers.
 *   <li>A maintainer who opened the issue doesn't answer it: an answer comes from someone other than the person asking.
 *   <li>Empty comments are skipped. The rest are joined oldest first, with a {@code ---} line between them.
 * </ul>
 */
final class MaintainerAnswer {

    private static final Set<String> MAINTAINER_ROLES = Set.of("MEMBER", "OWNER");

    private static final String SEPARATOR = "\n\n---\n\n";

    private MaintainerAnswer() {}

    /** The answer, or empty if no maintainer other than the issue's author wrote anything. */
    static Optional<String> of(String issueAuthor, List<CommentSnapshot> comments) {
        String answer = comments.stream()
                .filter(comment -> MAINTAINER_ROLES.contains(comment.authorAssociation()))
                .filter(comment -> !comment.authorLogin().equals(issueAuthor))
                .filter(comment -> comment.body() != null && !comment.body().isBlank())
                .sorted(Comparator.comparing(CommentSnapshot::createdAt))
                .map(comment -> comment.body().strip())
                .collect(Collectors.joining(SEPARATOR));
        return answer.isEmpty() ? Optional.empty() : Optional.of(answer);
    }
}
