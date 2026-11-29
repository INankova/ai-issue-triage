package io.github.inankova.triage.issues;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.time.Instant;
import org.hibernate.annotations.Immutable;

/**
 * A comment on an issue, as fetched for the issues that need one (P1.6). Read-only, like {@link Issue}: only
 * {@link IssueDiscussionWriter} writes the table.
 */
@Entity
@Immutable
public class IssueComment {

    @Id
    private Long id;

    /** The {@link Issue#getId() id} of the issue the comment belongs to. */
    private Long issueId;

    private long githubId;

    private String authorLogin;

    /** The author's role in the repository, such as {@code MEMBER} or {@code NONE}. */
    private String authorAssociation;

    private String body;

    private Instant createdAt;

    /** Only Hibernate creates instances, when it loads rows. */
    protected IssueComment() {}

    public Long getId() {
        return id;
    }

    public Long getIssueId() {
        return issueId;
    }

    public long getGithubId() {
        return githubId;
    }

    public String getAuthorLogin() {
        return authorLogin;
    }

    public String getAuthorAssociation() {
        return authorAssociation;
    }

    public String getBody() {
        return body;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
