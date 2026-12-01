package io.github.inankova.triage.triage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import io.github.inankova.triage.TestcontainersConfiguration;
import io.github.inankova.triage.issues.IssueRepository;
import io.github.inankova.triage.issues.IssueSnapshot;
import io.github.inankova.triage.issues.IssueState;
import io.github.inankova.triage.issues.IssueWriter;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/**
 * Classifying a stored issue from start to end (ROADMAP P3.4): the issue comes from the database, goes through the
 * prompt, the gateway and the parser, and the result lands in {@code triage_result}. Only the model is stubbed; Ollama's
 * chat model is switched off with {@code spring.ai.model.chat=none}. Each test runs in a transaction that is rolled
 * back afterwards.
 */
@SpringBootTest(properties = "spring.ai.model.chat=none")
@Import({TestcontainersConfiguration.class, IssueTriageIntegrationTests.StubModelConfiguration.class})
@Transactional
class IssueTriageIntegrationTests {

    private static final String REPO = "spring-projects/spring-boot";

    private static final String VALID = """
            ```json
            {"category": "BUG", "regression": true, "confidence": 0.9, "rationale": "Startup fails after an upgrade."}
            ```""";

    /** Answers with the queued texts, the way Ollama would, and remembers every prompt. */
    static final class ScriptedChatModel implements ChatModel {

        final Deque<String> answers = new ArrayDeque<>();

        final List<Prompt> prompts = new ArrayList<>();

        @Override
        public ChatResponse call(Prompt prompt) {
            prompts.add(prompt);
            return new ChatResponse(
                    List.of(new Generation(new AssistantMessage(answers.removeFirst()))),
                    ChatResponseMetadata.builder()
                            .model("llama3.2")
                            .usage(new DefaultUsage(700, 60))
                            .build());
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class StubModelConfiguration {

        @Bean
        ScriptedChatModel chatModel() {
            return new ScriptedChatModel();
        }
    }

    private final IssueTriage triage;

    private final IssueWriter issueWriter;

    private final IssueRepository issues;

    private final ScriptedChatModel model;

    private final JdbcClient jdbc;

    private final EntityManager entityManager;

    IssueTriageIntegrationTests(
            @Autowired IssueTriage triage,
            @Autowired IssueWriter issueWriter,
            @Autowired IssueRepository issues,
            @Autowired ScriptedChatModel model,
            @Autowired JdbcClient jdbc,
            @Autowired EntityManager entityManager) {
        this.triage = triage;
        this.issueWriter = issueWriter;
        this.issues = issues;
        this.model = model;
        this.jdbc = jdbc;
        this.entityManager = entityManager;
    }

    @BeforeEach
    void storeAnIssueAndResetTheModel() {
        model.answers.clear();
        model.prompts.clear();
        issueWriter.upsert(issue101("After upgrading to 3.5.0 the app no longer starts.", List.of()));
    }

    @Test
    void reusesTheResultWhenAReimportLeavesTheIssueUnchanged() {
        model.answers.add(VALID);
        SavedTriage first = triage.triage(REPO, 101);

        // The next import brings the same title and body; a new label doesn't change the content hash.
        reimport(issue101("After upgrading to 3.5.0 the app no longer starts.", List.of("type: bug")));
        SavedTriage second = triage.triage(REPO, 101);

        assertThat(model.prompts).hasSize(1); // no second model call
        assertThat(first.reused()).isFalse();
        assertThat(second.reused()).isTrue();
        assertThat(second.id()).isEqualTo(first.id());
        assertThat(second.status()).isEqualTo(first.status());
        assertThat(second.outcome()).isEqualTo(first.outcome());
    }

    @Test
    void classifiesAgainWhenTheIssueChanged() {
        model.answers.add(VALID);
        model.answers.add(VALID);
        SavedTriage first = triage.triage(REPO, 101);

        reimport(issue101("After upgrading to 3.5.0 the app no longer starts. Here is a sample.", List.of()));
        SavedTriage second = triage.triage(REPO, 101);

        assertThat(model.prompts).hasSize(2);
        assertThat(second.reused()).isFalse();
        assertThat(second.id()).isNotEqualTo(first.id());
    }

    @Test
    void triesAgainAfterInvalidOutputInsteadOfReusingIt() {
        model.answers.add("I think this is a bug.");
        model.answers.add("Still a bug, I promise.");
        model.answers.add(VALID);
        triage.triage(REPO, 101);

        SavedTriage second = triage.triage(REPO, 101);

        assertThat(second.reused()).isFalse();
        assertThat(second.status()).isEqualTo(TriageStatus.NEEDS_REVIEW);
        assertThat(model.prompts).hasSize(3);
    }

    /**
     * Stores the issue again, the way the next import would. The test's transaction keeps the issue JPA has already
     * loaded, which wouldn't see the change made with plain SQL, so it is cleared here. The app itself reads each issue in
     * a short transaction of its own.
     */
    private void reimport(IssueSnapshot issue) {
        issueWriter.upsert(issue);
        entityManager.clear();
    }

    private static IssueSnapshot issue101(String body, List<String> labels) {
        return new IssueSnapshot(
                9_000_101L,
                REPO,
                101,
                "Startup fails after upgrade",
                body,
                IssueState.OPEN,
                null,
                labels,
                "example-user-1",
                false,
                "https://github.com/spring-projects/spring-boot/issues/101",
                0,
                Instant.parse("2025-03-01T00:00:00Z"),
                Instant.parse("2025-03-01T00:00:00Z"),
                null);
    }

    @Test
    void classifiesAStoredIssueAndSavesTheResult() {
        model.answers.add(VALID);

        SavedTriage saved = triage.triage(REPO, 101);

        assertThat(model.prompts.getFirst().getUserMessage().getText())
                .contains("<title>Startup fails after upgrade</title>")
                .contains("After upgrading to 3.5.0 the app no longer starts.");
        assertThat(saved.status()).isEqualTo(TriageStatus.NEEDS_REVIEW); // no auto-accept threshold is set
        StoredRow row = row(saved.id());
        assertThat(row.issueId()).isEqualTo(issueId(101));
        assertThat(row.category()).isEqualTo("BUG");
        assertThat(row.regression()).isTrue();
        assertThat(row.confidence()).isEqualTo(0.9);
        assertThat(row.rationale()).isEqualTo("Startup fails after an upgrade.");
        assertThat(row.status()).isEqualTo("NEEDS_REVIEW");
        assertThat(row.error()).isNull();
        assertThat(row.attempts()).isEqualTo(1);
        assertThat(row.model()).isEqualTo("llama3.2");
        assertThat(row.promptVersion()).isEqualTo("v1");
        // The result points at the logged model call.
        assertThat(callPurpose(row.llmCallId())).isEqualTo("triage");
    }

    @Test
    void savesInvalidOutputWhenTheRetryFailsToo() {
        model.answers.add("I think this is a bug.");
        model.answers.add("Still a bug, I promise.");

        SavedTriage saved = triage.triage(REPO, 101);

        assertThat(saved.status()).isEqualTo(TriageStatus.INVALID_OUTPUT);
        StoredRow row = row(saved.id());
        assertThat(row.status()).isEqualTo("INVALID_OUTPUT");
        assertThat(row.error()).isEqualTo("the answer contains no JSON object");
        assertThat(row.category()).isNull();
        assertThat(row.regression()).isNull();
        assertThat(row.confidence()).isNull();
        assertThat(row.rationale()).isNull();
        assertThat(row.attempts()).isEqualTo(2);
        assertThat(model.prompts).hasSize(2);
        assertThat(jdbc.sql("SELECT count(*) FROM llm_call WHERE purpose = 'triage'")
                        .query(Long.class)
                        .single())
                .isEqualTo(2); // both calls are logged
    }

    @Test
    void refusesAnIssueThatIsNotStored() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> triage.triage(REPO, 999))
                .withMessageContaining("spring-projects/spring-boot#999");
        assertThat(model.prompts).isEmpty();
    }

    private long issueId(int number) {
        return issues.findByRepoAndNumber(REPO, number).orElseThrow().getId();
    }

    private String callPurpose(long llmCallId) {
        return jdbc.sql("SELECT purpose FROM llm_call WHERE id = :id")
                .param("id", llmCallId)
                .query(String.class)
                .single();
    }

    private record StoredRow(
            long issueId,
            long llmCallId,
            String promptVersion,
            String model,
            String category,
            Boolean regression,
            Double confidence,
            String rationale,
            String status,
            String error,
            int attempts) {}

    private StoredRow row(long id) {
        return jdbc.sql("SELECT * FROM triage_result WHERE id = :id")
                .param("id", id)
                .query((rs, rowNumber) -> new StoredRow(
                        rs.getLong("issue_id"),
                        rs.getLong("llm_call_id"),
                        rs.getString("prompt_version"),
                        rs.getString("model"),
                        rs.getString("category"),
                        rs.getObject("is_regression", Boolean.class),
                        rs.getObject("confidence", Double.class),
                        rs.getString("rationale"),
                        rs.getString("status"),
                        rs.getString("error"),
                        rs.getInt("attempts")))
                .single();
    }
}
