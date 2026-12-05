package io.github.inankova.triage.replies.internal;

import io.github.inankova.triage.ingestion.IssueCommentSync;
import io.github.inankova.triage.issues.Issue;
import io.github.inankova.triage.issues.IssueRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Builds the knowledge base (ROADMAP P7.1): for each closed issue that is due for a check, it fetches the comments from
 * GitHub, works out what the maintainers answered, and stores that, or that there was no answer.
 *
 * <p>Each check is stored as soon as it is done, so a stopped build continues where it stopped. The check is recorded
 * last, after the comments: if the build stops in between, the issue is simply checked again.
 */
@Component
class KnowledgeBaseBuilder {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeBaseBuilder.class);

    /** Issues loaded from the database at a time; also how often a progress line is logged. */
    private static final int BATCH_SIZE = 100;

    private final IssueRepository issues;

    private final IssueCommentSync comments;

    private final KnowledgeSourceStore store;

    private final Clock clock;

    KnowledgeBaseBuilder(IssueRepository issues, IssueCommentSync comments, KnowledgeSourceStore store, Clock clock) {
        this.issues = issues;
        this.comments = comments;
        this.store = store;
        this.clock = clock;
    }

    /** Checks the issues that are due, newest first, but no more than {@code limit} of them. */
    Result build(String repo, int limit) {
        if (limit < 1) {
            throw new IllegalArgumentException("The limit must be at least 1, was " + limit);
        }
        List<Long> due = store.issuesToCheck(repo);
        List<Long> ids = due.subList(0, Math.min(limit, due.size()));
        log.info("{} closed issues of {} are due for a check; checking {}", due.size(), repo, ids.size());

        int fetched = 0;
        int leftOut = 0;
        int answered = 0;
        for (int from = 0; from < ids.size(); from += BATCH_SIZE) {
            // findByIdIn returns the issues in any order; sort them back to newest first.
            List<Issue> batch = issues.findByIdIn(ids.subList(from, Math.min(from + BATCH_SIZE, ids.size()))).stream()
                    .sorted(Comparator.comparingInt(Issue::getNumber).reversed())
                    .toList();
            for (Issue issue : batch) {
                // The time before the request: a comment added while we fetch moves updated_at past it.
                Instant checkedAt = clock.instant();
                if (!KnowledgeSourceRules.isCandidate(issue)) {
                    store.save(issue.getId(), null, checkedAt);
                    leftOut++;
                    continue;
                }
                Optional<String> answer = MaintainerAnswer.of(issue.getAuthorLogin(), comments.syncComments(issue));
                store.save(issue.getId(), answer.orElse(null), checkedAt);
                fetched++;
                if (answer.isPresent()) {
                    answered++;
                }
            }
            log.info(
                    "{} of {} checked: {} answered by a maintainer, {} left out",
                    fetched + leftOut,
                    ids.size(),
                    answered,
                    leftOut);
        }
        return new Result(fetched, leftOut, answered);
    }

    /**
     * What a build did.
     *
     * @param fetched issues whose comments were fetched from GitHub
     * @param leftOut issues the rules left out, without a request ({@link KnowledgeSourceRules})
     * @param answered fetched issues with a maintainer answer, now in the knowledge base
     */
    record Result(int fetched, int leftOut, int answered) {}
}
