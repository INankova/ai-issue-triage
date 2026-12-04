package io.github.inankova.triage.similarity.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.inankova.triage.TestcontainersConfiguration;
import io.github.inankova.triage.issues.Issue;
import io.github.inankova.triage.issues.IssueRepository;
import io.github.inankova.triage.issues.IssueSnapshot;
import io.github.inankova.triage.issues.IssueState;
import io.github.inankova.triage.issues.IssueWriter;
import io.github.inankova.triage.llm.LlmEmbeddings;
import io.github.inankova.triage.llm.LlmGateway;
import io.github.inankova.triage.similarity.EmbeddingText;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Embedding issues through the gateway, with the model stubbed, and storing the vectors (ROADMAP P5.1). */
@DataJpaTest
@Import({TestcontainersConfiguration.class, IssueWriter.class})
class IssueEmbedderTests {

    private static final String REPO = "spring-projects/spring-boot";

    private static final Instant NOW = Instant.parse("2026-12-04T09:00:00Z");

    private final IssueWriter issueWriter;

    private final IssueRepository issues;

    private final IssueEmbeddingStore store;

    private final LlmGateway gateway = mock(LlmGateway.class);

    private final IssueEmbedder embedder;

    IssueEmbedderTests(
            @Autowired IssueWriter issueWriter, @Autowired IssueRepository issues, @Autowired JdbcClient jdbc) {
        this.issueWriter = issueWriter;
        this.issues = issues;
        this.store = new IssueEmbeddingStore(jdbc);
        this.embedder = new IssueEmbedder(gateway, store, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @BeforeEach
    void storeTwoIssues() {
        store(101, "Startup fails after upgrade", "The app doesn't start.");
        store(102, "Wrong default in the docs", null);
    }

    @Test
    void embedsTheIssuesInOneCallAndStoresEachVector() {
        Issue first = issue(101);
        Issue second = issue(102);
        List<String> texts = List.of(
                EmbeddingText.of(first.getTitle(), first.getBody()),
                EmbeddingText.of(second.getTitle(), second.getBody()));
        float[] firstVector = vector(0.001f);
        float[] secondVector = vector(0.002f);
        given(gateway.embed(IssueEmbedder.PURPOSE, texts))
                .willReturn(new LlmEmbeddings(
                        7, List.of(firstVector, secondVector), "all-MiniLM-L6-v2", 0, Duration.ofMillis(40)));

        int embedded = embedder.embed(List.of(first, second));

        assertThat(embedded).isEqualTo(2);
        then(gateway).should().embed(IssueEmbedder.PURPOSE, texts); // one call for the batch
        assertThat(store.find(first.getId()).orElseThrow().vector()).containsExactly(firstVector);
        assertThat(store.find(second.getId()).orElseThrow().vector()).containsExactly(secondVector);
        // The content hash is the one the text was made from, so an edited issue can be found and embedded again.
        assertThat(store.find(first.getId()).orElseThrow().contentHash()).isEqualTo(first.getContentHash());
        assertThat(store.find(first.getId()).orElseThrow().model()).isEqualTo("all-MiniLM-L6-v2");
    }

    @Test
    void callsNoModelForNoIssues() {
        assertThat(embedder.embed(List.of())).isZero();
        verifyNoInteractions(gateway);
    }

    private Issue issue(int number) {
        return issues.findByRepoAndNumber(REPO, number).orElseThrow();
    }

    private void store(int number, String title, String body) {
        issueWriter.upsert(new IssueSnapshot(
                9_000_000L + number,
                REPO,
                number,
                title,
                body,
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

    /** 384 numbers: step, 2 × step, 3 × step, … */
    private static float[] vector(float step) {
        float[] vector = new float[IssueEmbeddingStore.DIMENSIONS];
        for (int i = 0; i < vector.length; i++) {
            vector[i] = (i + 1) * step;
        }
        return vector;
    }
}
