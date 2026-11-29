package io.github.inankova.triage.issues;

import java.util.List;
import org.springframework.data.repository.Repository;

/** Read access to stored comments; {@link IssueDiscussionWriter} does the writing. */
public interface IssueCommentRepository extends Repository<IssueComment, Long> {

    /** The comments of one issue, oldest first, so they read like the discussion on GitHub. */
    List<IssueComment> findByIssueIdOrderByCreatedAtAsc(Long issueId);
}
