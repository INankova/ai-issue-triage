package io.github.inankova.triage.similarity.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import io.github.inankova.triage.TestcontainersConfiguration;
import io.github.inankova.triage.issues.IssueSnapshot;
import io.github.inankova.triage.issues.IssueState;
import io.github.inankova.triage.issues.IssueWriter;
import io.github.inankova.triage.similarity.SimilarIssue;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.transaction.BeforeTransaction;

/**
 * The similar-issues search with known vectors (ROADMAP P5.3): cosine distance with {@code <=>}, earlier issues only,
 * never the issue itself. Each vector has 384 numbers, of which only the first two are set, so the cosine similarity
 * is easy to work out by hand.
 */
@DataJpaTest
@Import({TestcontainersConfiguration.class, IssueWriter.class})
class SimilarIssueSearchTests {

    private static final String REPO = "spring-projects/spring-boot";

    private static final String SANDBOX = "example-user-1/sandbox";

    private static final Instant NOW = Instant.parse("2026-12-04T09:00:00Z");

    private final IssueWriter issueWriter;

    private final JdbcClient jdbc;

    private final IssueEmbeddingStore store;

    private final SimilarIssueSearch search;

    SimilarIssueSearchTests(@Autowired IssueWriter issueWriter, @Autowired JdbcClient jdbc) {
        this.issueWriter = issueWriter;
        this.jdbc = jdbc;
        this.store = new IssueEmbeddingStore(jdbc);
        this.search = new SimilarIssueSearch(jdbc);
    }

    /** Clears away the rows earlier tests rolled back, or the index can miss rows (DESIGN §16). */
    @BeforeTransaction
    void removeRowsThatEarlierTestsRolledBack() {
        jdbc.sql("VACUUM issue_embedding").update();
    }

    /**
     * #200 is the issue we search from, created in June 2025, pointing along (1, 0). Against it:
     *
     * <ul>
     *   <li>#101 (1, 0.1), older: similarity 0.995;
     *   <li>#102 (1, 1), older: 0.707;
     *   <li>#103 (0, 1), older: 0, at a right angle;
     *   <li>#300 (1, 0), newer and identical: left out, because it came later;
     *   <li>#104, older, without an embedding: left out.
     * </ul>
     */
    @BeforeEach
    void storeIssuesWithKnownVectors() {
        embedded(101, "2024-01-10T00:00:00Z", 1, 0.1f);
        embedded(102, "2024-02-10T00:00:00Z", 1, 1);
        embedded(103, "2024-03-10T00:00:00Z", 0, 1);
        store(104, "2024-04-10T00:00:00Z");
        embedded(200, "2025-06-01T00:00:00Z", 1, 0);
        embedded(300, "2025-07-01T00:00:00Z", 1, 0);
    }

    @Test
    void findsEarlierIssuesMostSimilarFirst() {
        List<SimilarIssue> similar = search.findSimilar(REPO, 200, 5);

        assertThat(similar).extracting(SimilarIssue::number).containsExactly(101, 102, 103);
        assertThat(similar.get(0).similarity()).isCloseTo(0.995, within(0.001));
        assertThat(similar.get(1).similarity()).isCloseTo(0.707, within(0.001));
        assertThat(similar.get(2).similarity()).isCloseTo(0.0, within(0.001));
        assertThat(similar.getFirst().title()).isEqualTo("Issue #101");
        assertThat(similar.getFirst().htmlUrl()).isEqualTo("https://github.com/spring-projects/spring-boot/issues/101");
        assertThat(similar.getFirst().createdAt()).isEqualTo(Instant.parse("2024-01-10T00:00:00Z"));
    }

    @Test
    void returnsAtMostTheLimit() {
        assertThat(search.findSimilar(REPO, 200, 2))
                .extracting(SimilarIssue::number)
                .containsExactly(101, 102);
    }

    @Test
    void findsNothingForAnIssueWithoutAnEmbeddingOrNotStored() {
        assertThat(search.findSimilar(REPO, 104, 5)).isEmpty();
        assertThat(search.findSimilar(REPO, 999, 5)).isEmpty();
    }

    @Test
    void findsOnlyIssuesOfTheSameRepository() {
        // A webhook can bring in issues of another repository (P6.4). Issue numbers and links only mean something
        // within one repository, so its issues are never candidates for these, nor these for its.
        embedded(SANDBOX, 50, "2024-05-10T00:00:00Z", 1, 0); // older than #200 and pointing the same way
        embedded(SANDBOX, 400, "2025-08-01T00:00:00Z", 1, 0); // newer than every spring-boot issue here

        assertThat(search.findSimilar(REPO, 200, 5))
                .extracting(SimilarIssue::number)
                .containsExactly(101, 102, 103);
        assertThat(search.findSimilar(SANDBOX, 400, 5))
                .extracting(SimilarIssue::number)
                .containsExactly(50);
    }

    @Test
    void findsNothingForTheOldestIssue() {
        assertThat(search.findSimilar(REPO, 101, 5)).isEmpty();
    }

    private void embedded(int number, String createdAt, float x, float y) {
        embedded(REPO, number, createdAt, x, y);
    }

    private void embedded(String repo, int number, String createdAt, float x, float y) {
        long issueId = store(repo, number, createdAt);
        float[] vector = new float[IssueEmbeddingStore.DIMENSIONS];
        vector[0] = x;
        vector[1] = y;
        store.save(issueId, "all-MiniLM-L6-v2", "hash-" + number, vector, NOW);
    }

    private long store(int number, String createdAt) {
        return store(REPO, number, createdAt);
    }

    private long store(String repo, int number, String createdAt) {
        return issueWriter
                .upsert(new IssueSnapshot(
                        (repo.equals(REPO) ? 9_000_000L : 8_000_000L) + number,
                        repo,
                        number,
                        "Issue #" + number,
                        "Body of #" + number,
                        IssueState.CLOSED,
                        "completed",
                        List.of(),
                        "example-user-1",
                        false,
                        "https://github.com/" + repo + "/issues/" + number,
                        0,
                        Instant.parse(createdAt),
                        Instant.parse(createdAt),
                        Instant.parse(createdAt)))
                .id();
    }
}
