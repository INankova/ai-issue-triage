package io.github.inankova.triage;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.inankova.triage.issues.IssueSnapshot;
import io.github.inankova.triage.issues.IssueState;
import io.github.inankova.triage.issues.IssueWriter;
import io.github.inankova.triage.issues.UpsertedIssue;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;

/**
 * The pipeline from end to end (ROADMAP P6.3): an upserted issue goes through the job queue to its embedding, its
 * classification and its duplicate check, run by the workers on their own as in the app. Only the two models are
 * stubbed: Ollama's chat model is switched off, and the tests have no embedding model of their own.
 */
@SpringBootTest(properties = {"triage.jobs.enabled=true", "spring.ai.model.chat=none"})
@Import({TestcontainersConfiguration.class, PipelineIntegrationTests.StubModels.class})
@DirtiesContext // closes this context after the test, so its workers don't keep polling in the test context cache
class PipelineIntegrationTests {

    private static final String REPO = "spring-projects/spring-boot";

    private final IssueWriter issueWriter;

    private final JdbcClient jdbc;

    PipelineIntegrationTests(@Autowired IssueWriter issueWriter, @Autowired JdbcClient jdbc) {
        this.issueWriter = issueWriter;
        this.jdbc = jdbc;
    }

    @Test
    void theWorkersEmbedClassifyAndCheckANewIssueForDuplicates() throws InterruptedException {
        UpsertedIssue earlier = issueWriter.upsert(snapshot(100, IssueState.CLOSED, "2025-01-10T09:00:00Z"));
        awaitDoneJobs(1); // its embedding, which the duplicate check of the new issue will find

        UpsertedIssue issue = issueWriter.upsert(snapshot(101, IssueState.OPEN, "2025-03-01T09:00:00Z"));
        awaitDoneJobs(4);

        String hash = issue.contentHash();
        assertThat(jobs())
                .containsExactlyInAnyOrder(
                        "EMBED embed:" + earlier.id() + ":" + earlier.contentHash(), // a closed issue: only this
                        "EMBED embed:" + issue.id() + ":" + hash,
                        "CLASSIFY classify:" + issue.id() + ":" + hash + ":v1",
                        "DUPLICATE_CHECK duplicate-check:" + issue.id() + ":" + hash + ":v1");
        assertThat(count("SELECT count(*) FROM issue_embedding")).isEqualTo(2);
        assertThat(jdbc.sql("SELECT category FROM triage_result WHERE issue_id = :id")
                        .param("id", issue.id())
                        .query(String.class)
                        .single())
                .isEqualTo("BUG");
        assertThat(jdbc.sql("""
                                SELECT d.status || ' of #' || original.number
                                FROM duplicate_candidate d JOIN issue original ON original.id = d.duplicate_of_issue_id
                                WHERE d.issue_id = :id
                                """).param("id", issue.id()).query(String.class).single())
                .isEqualTo("DUPLICATE of #100"); // a suggestion for a reviewer; nothing closes the issue

        issueWriter.upsert(snapshot(101, IssueState.OPEN, "2025-03-01T09:00:00Z")); // a resync, same text
        assertThat(count("SELECT count(*) FROM job")).isEqualTo(4); // queues nothing new
    }

    /** Waits until this many jobs are done; on a timeout it shows every job with its last error. */
    private void awaitDoneJobs(int expected) throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        while (count("SELECT count(*) FROM job WHERE status = 'DONE'") < expected) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("Expected " + expected + " done jobs, but the queue holds "
                        + jdbc.sql("SELECT type || ' ' || status || ' ' || coalesce(last_error, '') FROM job")
                                .query(String.class)
                                .list());
            }
            Thread.sleep(100);
        }
    }

    private List<String> jobs() {
        return jdbc.sql("SELECT type || ' ' || idempotency_key FROM job WHERE status = 'DONE'")
                .query(String.class)
                .list();
    }

    private int count(String sql) {
        return jdbc.sql(sql).query(Integer.class).single();
    }

    private static IssueSnapshot snapshot(int number, IssueState state, String createdAt) {
        Instant created = Instant.parse(createdAt);
        return new IssueSnapshot(
                9_000_000L + number,
                REPO,
                number,
                "Application fails to start with a NullPointerException after upgrading",
                "After upgrading to 3.5.0 the application no longer starts.",
                state,
                null,
                List.of(),
                "example-user-1",
                false,
                "https://github.com/" + REPO + "/issues/" + number,
                0,
                created,
                created,
                state == IssueState.CLOSED ? created.plus(Duration.ofDays(1)) : null);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class StubModels {

        @Bean
        ChatModel chatModel() {
            return new StubChatModel();
        }

        @Bean
        EmbeddingModel embeddingModel() {
            return new StubEmbeddingModel();
        }
    }

    /** Answers as Ollama might: a verdict for the duplicate judge, whose prompt lists candidates, else a category. */
    static final class StubChatModel implements ChatModel {

        @Override
        public ChatResponse call(Prompt prompt) {
            String answer = prompt.getContents().contains("<candidate number=")
                    ? "{\"duplicateOf\": 100, \"confidence\": 0.8, \"rationale\": \"The same failure at startup.\"}"
                    : "{\"category\": \"BUG\", \"regression\": true, \"confidence\": 0.9,"
                            + " \"rationale\": \"Startup fails after an upgrade.\"}";
            return new ChatResponse(
                    List.of(new Generation(new AssistantMessage(answer))),
                    ChatResponseMetadata.builder()
                            .model("llama3.2")
                            .usage(new DefaultUsage(700, 60))
                            .build());
        }
    }

    /** Gives every text the same vector, so every earlier issue is as near as can be. */
    static final class StubEmbeddingModel implements EmbeddingModel {

        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            List<Embedding> embeddings = new ArrayList<>();
            for (int i = 0; i < request.getInstructions().size(); i++) {
                float[] vector = new float[384];
                Arrays.fill(vector, 0.05f);
                embeddings.add(new Embedding(vector, i));
            }
            return new EmbeddingResponse(embeddings);
        }

        @Override
        public float[] embed(Document document) {
            throw new UnsupportedOperationException("the gateway embeds through call()");
        }
    }
}
