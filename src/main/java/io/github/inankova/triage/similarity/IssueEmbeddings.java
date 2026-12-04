package io.github.inankova.triage.similarity;

import io.github.inankova.triage.issues.Issue;
import java.util.List;

/** Embeds issues and stores their vectors in {@code issue_embedding} (ROADMAP P5.1). */
public interface IssueEmbeddings {

    /**
     * Embeds these issues in one model call through the llm gateway, and stores one vector per issue, replacing an
     * older one. The backfill (P5.2) calls this in batches.
     *
     * @return how many issues were embedded
     * @throws io.github.inankova.triage.llm.LlmException if the model fails; nothing is stored then
     */
    int embed(List<Issue> issues);
}
