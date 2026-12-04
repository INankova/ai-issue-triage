package io.github.inankova.triage.similarity.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import io.github.inankova.triage.TestcontainersConfiguration;
import io.github.inankova.triage.issues.Issue;
import io.github.inankova.triage.issues.IssueRepository;
import io.github.inankova.triage.issues.IssueSnapshot;
import io.github.inankova.triage.issues.IssueState;
import io.github.inankova.triage.issues.IssueWriter;
import io.github.inankova.triage.similarity.IssueEmbeddings;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/** The backfill: embed every stored issue that has no embedding from its current text, in batches (ROADMAP P5.2). */
@DataJpaTest
@Import({TestcontainersConfiguration.class, IssueWriter.class})
class EmbedCommandTests {

    private static final String REPO = "spring-projects/spring-boot";

    private static final Instant NOW = Instant.parse("2026-12-04T09:00:00Z");

    private final IssueWriter issueWriter;

    private final IssueRepository issues;

    private final IssueEmbeddingStore store;

    private final IssueEmbeddings embeddings = mock(IssueEmbeddings.class);

    /** The issue numbers of each batch the command handed over. */
    private final List<List<Integer>> batches = new ArrayList<>();

    private final EmbedCommand command;

    EmbedCommandTests(
            @Autowired IssueWriter issueWriter, @Autowired IssueRepository issues, @Autowired JdbcClient jdbc) {
        this.issueWriter = issueWriter;
        this.issues = issues;
        this.store = new IssueEmbeddingStore(jdbc);
        this.command = new EmbedCommand(issues, store, embeddings, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    /**
     * Four issues: #101 and #102 were never embedded, #103 is embedded from its current text, and #104 was embedded
     * before it was edited.
     */
    @BeforeEach
    void storeIssues() {
        store(101, "First");
        store(102, "Second");
        store(103, "Third");
        store(104, "Fourth");
        Issue third = issue(103);
        store.save(
                third.getId(),
                "all-MiniLM-L6-v2",
                third.getContentHash(),
                new float[IssueEmbeddingStore.DIMENSIONS],
                NOW);
        store.save(
                issue(104).getId(),
                "all-MiniLM-L6-v2",
                "hash-before-the-edit",
                new float[IssueEmbeddingStore.DIMENSIONS],
                NOW);
        given(embeddings.embed(anyList())).willAnswer(call -> {
            List<Issue> batch = call.getArgument(0);
            batches.add(batch.stream().map(Issue::getNumber).sorted().toList());
            return batch.size();
        });
    }

    @Test
    void embedsOnlyWhatIsMissingOrStaleInBatches() {
        EmbedCommand.Result result = command.backfill(REPO, 2);

        assertThat(batches).containsExactly(List.of(101, 102), List.of(104)); // by id, two at a time
        assertThat(result.embedded()).isEqualTo(3);
        assertThat(result.upToDate()).isEqualTo(1); // #103
    }

    @Test
    void doesNothingWhenEveryIssueIsUpToDate() {
        for (int number : List.of(101, 102, 104)) {
            Issue issue = issue(number);
            store.save(
                    issue.getId(),
                    "all-MiniLM-L6-v2",
                    issue.getContentHash(),
                    new float[IssueEmbeddingStore.DIMENSIONS],
                    NOW);
        }

        EmbedCommand.Result result = command.backfill(REPO, 10);

        assertThat(result.embedded()).isZero();
        assertThat(result.upToDate()).isEqualTo(4);
        assertThat(batches).isEmpty();
    }

    @Test
    void refusesABatchSizeBelowOne() {
        assertThatIllegalArgumentException().isThrownBy(() -> command.backfill(REPO, 0));
        verify(embeddings, never()).embed(anyList());
    }

    private Issue issue(int number) {
        return issues.findByRepoAndNumber(REPO, number).orElseThrow();
    }

    private void store(int number, String title) {
        issueWriter.upsert(new IssueSnapshot(
                9_000_000L + number,
                REPO,
                number,
                title,
                "Body of #" + number,
                IssueState.CLOSED,
                "completed",
                List.of(),
                "example-user-1",
                false,
                "https://github.com/spring-projects/spring-boot/issues/" + number,
                0,
                Instant.parse("2025-03-01T00:00:00Z"),
                Instant.parse("2025-03-02T00:00:00Z"),
                Instant.parse("2025-03-02T00:00:00Z")));
    }
}
