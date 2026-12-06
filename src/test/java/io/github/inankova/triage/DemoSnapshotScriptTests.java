package io.github.inankova.triage;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

/**
 * {@code scripts/demo-snapshot.sql}, which turns a copy of the development database into the public demo's snapshot
 * (ROADMAP P8.4). It runs here inside the test's transaction, as psql runs it with {@code --single-transaction}, and the
 * transaction is rolled back afterwards.
 */
@DataJpaTest
@Import(TestcontainersConfiguration.class)
class DemoSnapshotScriptTests {

    private static final OffsetDateTime NOW =
            Instant.parse("2026-12-06T12:00:00Z").atOffset(ZoneOffset.UTC);

    private final JdbcClient jdbc;

    private final DataSource dataSource;

    DemoSnapshotScriptTests(@Autowired JdbcClient jdbc, @Autowired DataSource dataSource) {
        this.jdbc = jdbc;
        this.dataSource = dataSource;
    }

    /**
     * Four issues: #101 has a classification, #102 a reply draft, #103 a duplicate check, and #104 nothing. Each has an
     * embedding and a comment, and there is a knowledge source, a cross-reference, a job and an import run.
     */
    @BeforeEach
    void storeADevelopmentDatabase() {
        long classified = issue(101);
        long drafted = issue(102);
        long checked = issue(103);
        long other = issue(104);
        long call = llmCall();
        jdbc.sql("""
                        INSERT INTO triage_result (issue_id, llm_call_id, prompt_version, model, category, is_regression,
                                                   confidence, rationale, status, attempts, created_at)
                        VALUES (:issueId, :callId, 'v1', 'llama3.2', 'BUG', false, 0.9, 'A stack trace.', 'NEEDS_REVIEW',
                                1, :now)""")
                .param("issueId", classified)
                .param("callId", call)
                .param("now", NOW)
                .update();
        jdbc.sql("""
                        INSERT INTO reply_draft (issue_id, content_hash, status, kind, body_markdown, prompt_version,
                                                 model, attempts, created_at)
                        VALUES (:issueId, 'hash', 'DRAFT', 'ANSWER', 'Thanks for the report.', 'v1', 'llama3.2', 1, :now)""").param("issueId", drafted).param("now", NOW).update();
        jdbc.sql("""
                        INSERT INTO duplicate_candidate (issue_id, candidates, status, confidence, rationale, llm_call_id,
                                                         prompt_version, model, attempts, created_at)
                        VALUES (:issueId, '{104}', 'NOT_DUPLICATE', 0.8, 'Another problem.', :callId, 'v1', 'llama3.2',
                                1, :now)""")
                .param("issueId", checked)
                .param("callId", call)
                .param("now", NOW)
                .update();
        jdbc.sql(
                        "INSERT INTO knowledge_source (issue_id, answer, checked_at) VALUES (:issueId, 'Use the property.', :now)")
                .param("issueId", other)
                .param("now", NOW)
                .update();
        jdbc.sql("""
                        INSERT INTO issue_cross_reference (issue_id, source_repo, source_number, source_is_pull_request,
                                                           created_at)
                        VALUES (:issueId, 'spring-projects/spring-boot', 105, true, :now)""").param("issueId", other).param("now", NOW).update();
        jdbc.sql("""
                        INSERT INTO job (type, payload, status, max_attempts, run_after, idempotency_key, created_at,
                                         updated_at)
                        VALUES ('CLASSIFY', '{"issue": 104}', 'PENDING', 3, :now, 'CLASSIFY:104', :now, :now)""").param("now", NOW).update();
        jdbc.sql("""
                        INSERT INTO import_run (repo, started_at, status)
                        VALUES ('spring-projects/spring-boot', :now, 'SUCCEEDED')""").param("now", NOW).update();
    }

    @ParameterizedTest
    @ValueSource(ints = {101, 102, 103})
    void keepsTheTextOfEveryIssueWithAResult(int number) {
        runTheScript();

        assertThat(body(number)).isEqualTo("Body of #" + number);
    }

    @Test
    void keepsOnlyWhatTheSimilarIssuesPanelNeedsOfTheOtherIssues() {
        runTheScript();

        assertThat(body(104)).isNull();
        assertThat(jdbc.sql("SELECT title FROM issue WHERE number = 104")
                        .query(String.class)
                        .single())
                .isEqualTo("Issue #104");
        assertThat(count("issue_embedding")).isEqualTo(4); // the panel searches all of them
    }

    @Test
    void keepsNoLoginsAndNoComments() {
        runTheScript();

        assertThat(jdbc.sql("SELECT DISTINCT author_login FROM issue")
                        .query(String.class)
                        .list())
                .containsExactly("");
        assertThat(count("issue_comment")).isZero();
    }

    @Test
    void dropsWhatOnlyTheDevelopmentMachineUses() {
        runTheScript();

        assertThat(count("knowledge_source")).isZero();
        assertThat(count("issue_cross_reference")).isZero();
        assertThat(count("job")).isZero();
        assertThat(count("import_run")).isZero();
    }

    @Test
    void keepsTheResultsAndWhatTheyCost() {
        runTheScript();

        assertThat(count("triage_result")).isEqualTo(1);
        assertThat(count("reply_draft")).isEqualTo(1);
        assertThat(count("duplicate_candidate")).isEqualTo(1);
        assertThat(count("llm_call")).isEqualTo(1);
    }

    /** Through Spring's DataSourceUtils, so the script joins the test's transaction. */
    private void runTheScript() {
        new ResourceDatabasePopulator(new FileSystemResource("scripts/demo-snapshot.sql")).execute(dataSource);
    }

    /** Stores an issue with an embedding and a comment, and returns its id. */
    private long issue(int number) {
        long issueId = jdbc.sql("""
                        INSERT INTO issue (github_id, repo, number, title, body, state, author_login, author_is_bot,
                                           html_url, created_at, updated_at, content_hash, synced_at)
                        VALUES (:githubId, 'spring-projects/spring-boot', :number, :title, :body, 'OPEN',
                                'example-user-1', false, :url, :now, :now, 'hash', :now)
                        RETURNING id""")
                .param("githubId", 9_000_000L + number)
                .param("number", number)
                .param("title", "Issue #" + number)
                .param("body", "Body of #" + number)
                .param("url", "https://github.com/spring-projects/spring-boot/issues/" + number)
                .param("now", NOW)
                .query(Long.class)
                .single();
        jdbc.sql("""
                        INSERT INTO issue_embedding (issue_id, model, content_hash, embedding, created_at)
                        VALUES (:issueId, 'all-MiniLM-L6-v2', 'hash', CAST(array_fill(0.1, ARRAY[384]) AS vector), :now)""").param("issueId", issueId).param("now", NOW).update();
        jdbc.sql("""
                        INSERT INTO issue_comment (issue_id, github_id, author_login, author_association, body, created_at)
                        VALUES (:issueId, :githubId, 'example-user-2', 'NONE', 'Same here.', :now)""")
                .param("issueId", issueId)
                .param("githubId", 7_000_000L + number)
                .param("now", NOW)
                .update();
        return issueId;
    }

    private long llmCall() {
        return jdbc.sql("""
                        INSERT INTO llm_call (purpose, provider, model, prompt_version, input_tokens, output_tokens,
                                              cost_usd, latency_ms, status, created_at)
                        VALUES ('triage', 'ollama', 'llama3.2', 'v1', 1100, 60, 0, 20000, 'OK', :now)
                        RETURNING id""").param("now", NOW).query(Long.class).single();
    }

    /** The issue's text, or {@code null} when it has none. */
    private String body(int number) {
        return jdbc.sql("SELECT body FROM issue WHERE number = :number")
                .param("number", number)
                .query(String.class)
                .list()
                .getFirst();
    }

    private long count(String table) {
        return jdbc.sql("SELECT count(*) FROM " + table).query(Long.class).single();
    }
}
