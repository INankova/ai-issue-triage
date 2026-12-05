package io.github.inankova.triage.replies;

import java.time.Instant;
import java.util.List;

/**
 * A reply draft as stored in {@code reply_draft}, for the review page (ROADMAP P7.3).
 *
 * @param id the row's id, which the approve and reject actions name
 * @param sources the issues in {@code draft.sources()}, in the same order, with their titles and links
 * @param issueChanged whether the issue's title or body changed after the draft was made; such a draft can't be
 *     approved
 * @param decidedAt when a reviewer approved or rejected it, or {@code null}
 */
public record StoredReply(
        long id,
        ReplyDraft draft,
        List<ReplySource> sources,
        boolean issueChanged,
        Instant createdAt,
        Instant decidedAt) {}
