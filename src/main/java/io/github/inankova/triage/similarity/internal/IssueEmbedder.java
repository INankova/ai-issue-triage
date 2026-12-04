package io.github.inankova.triage.similarity.internal;

import io.github.inankova.triage.issues.Issue;
import io.github.inankova.triage.llm.LlmEmbeddings;
import io.github.inankova.triage.llm.LlmGateway;
import io.github.inankova.triage.similarity.EmbeddingText;
import io.github.inankova.triage.similarity.IssueEmbeddings;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Turns issues into {@link EmbeddingText}, embeds the texts in one call through the llm gateway, which logs the call,
 * and stores one vector per issue with the content hash it was made from (ROADMAP P5.1).
 */
@Service
class IssueEmbedder implements IssueEmbeddings {

    /** The purpose logged in {@code llm_call}. */
    static final String PURPOSE = "embedding";

    private final LlmGateway gateway;

    private final IssueEmbeddingStore store;

    private final Clock clock;

    IssueEmbedder(LlmGateway gateway, IssueEmbeddingStore store, Clock clock) {
        this.gateway = gateway;
        this.store = store;
        this.clock = clock;
    }

    @Override
    public int embed(List<Issue> issues) {
        if (issues.isEmpty()) {
            return 0;
        }
        List<String> texts = issues.stream()
                .map(issue -> EmbeddingText.of(issue.getTitle(), issue.getBody()))
                .toList();
        LlmEmbeddings embeddings = gateway.embed(PURPOSE, texts);
        Instant now = clock.instant();
        for (int i = 0; i < issues.size(); i++) {
            Issue issue = issues.get(i);
            store.save(
                    issue.getId(),
                    embeddings.model(),
                    issue.getContentHash(),
                    embeddings.vectors().get(i),
                    now);
        }
        return issues.size();
    }
}
