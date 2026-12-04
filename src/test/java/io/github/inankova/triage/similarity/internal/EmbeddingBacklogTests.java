package io.github.inankova.triage.similarity.internal;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.inankova.triage.issues.IssueContentHash;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Which issues still need an embedding (ROADMAP P5.2). */
class EmbeddingBacklogTests {

    @Test
    void holdsIssuesWithoutAnEmbeddingAndIssuesEditedSinceTheirs() {
        List<IssueContentHash> issues = List.of(
                new IssueContentHash(1, "hash-a"), // never embedded
                new IssueContentHash(2, "hash-b"), // embedded from this text: done
                new IssueContentHash(3, "hash-c-edited")); // embedded before an edit
        Map<Long, String> embedded = Map.of(2L, "hash-b", 3L, "hash-c");

        assertThat(EmbeddingBacklog.of(issues, embedded)).containsExactly(1L, 3L);
    }

    @Test
    void isEmptyWhenEveryIssueIsEmbeddedFromItsCurrentText() {
        assertThat(EmbeddingBacklog.of(List.of(new IssueContentHash(1, "hash-a")), Map.of(1L, "hash-a")))
                .isEmpty();
    }
}
