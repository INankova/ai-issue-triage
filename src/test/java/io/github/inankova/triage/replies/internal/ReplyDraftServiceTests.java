package io.github.inankova.triage.replies.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.inankova.triage.TestcontainersConfiguration;
import io.github.inankova.triage.issues.Category;
import io.github.inankova.triage.issues.IssueRepository;
import io.github.inankova.triage.issues.IssueSnapshot;
import io.github.inankova.triage.issues.IssueState;
import io.github.inankova.triage.issues.IssueWriter;
import io.github.inankova.triage.llm.LlmGateway;
import io.github.inankova.triage.llm.LlmRequest;
import io.github.inankova.triage.llm.LlmResponse;
import io.github.inankova.triage.replies.DraftWithSources;
import io.github.inankova.triage.replies.KnowledgeBase;
import io.github.inankova.triage.replies.KnowledgeSource;
import io.github.inankova.triage.replies.ReplyDraft;
import io.github.inankova.triage.replies.ReplyDraft.Status;
import io.github.inankova.triage.replies.ReplyKind;
import io.github.inankova.triage.triage.TriageResults;
import io.github.inankova.triage.triage.TriageStatus;
import io.github.inankova.triage.triage.TriagedIssueDetail;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Drafting a reply (ROADMAP P7.2) with the knowledge base, the classification and the model stubbed, and the real
 * database for the issue's text and the stored draft.
 */
@DataJpaTest
@Import({TestcontainersConfiguration.class, IssueWriter.class})
class ReplyDraftServiceTests {

    private static final String REPO = "spring-projects/spring-boot";

    private static final Instant NOW = Instant.parse("2026-12-05T12:00:00Z");

    private final JdbcClient jdbc;

    private final KnowledgeBase knowledge = mock(KnowledgeBase.class);

    private final TriageResults triage = mock(TriageResults.class);

    private final LlmGateway gateway = mock(LlmGateway.class);

    private final ReplyDraftService drafter;

    /** The answers the stubbed model gives, one per call. */
    private final Deque<String> answers = new ArrayDeque<>();

    private final IssueWriter issueWriter;

    private long callId;

    ReplyDraftServiceTests(
            @Autowired IssueWriter issueWriter, @Autowired IssueRepository issues, @Autowired JdbcClient jdbc) {
        this.issueWriter = issueWriter;
        this.jdbc = jdbc;
        this.drafter = new ReplyDraftService(
                issues,
                triage,
                knowledge,
                gateway,
                new ReplyDraftStore(jdbc),
                new ReplyProperties("v1"),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    /** #500 is the new issue; #101 and #102 are the two nearest answered issues. */
    @BeforeEach
    void storeTheIssueAndStubTheRest() {
        issueWriter.upsert(new IssueSnapshot(
                9_000_500L,
                REPO,
                500,
                "server.port is ignored",
                "server.port=9090 has no effect.",
                IssueState.OPEN,
                null,
                List.of(),
                "example-user-1",
                false,
                "https://github.com/spring-projects/spring-boot/issues/500",
                0,
                Instant.parse("2026-12-01T00:00:00Z"),
                Instant.parse("2026-12-01T00:00:00Z"),
                null));
        given(knowledge.findSources(REPO, 500, ReplyDraftService.SOURCES))
                .willReturn(List.of(source(101, "SERVER_PORT wins."), source(102, "Check the active profile.")));
        given(triage.find(REPO, 500)).willReturn(Optional.of(classifiedAs(Category.BUG)));
        // A stored draft points at its llm_call row, so the stubbed calls need a real row to point at.
        callId = jdbc.sql("""
                        INSERT INTO llm_call (purpose, provider, model, prompt_version, input_tokens, output_tokens,
                                              cost_usd, latency_ms, status, created_at)
                        VALUES ('reply', 'ollama', 'llama3.2', 'v1', 1800, 120, 0, 20000, 'OK', now())
                        RETURNING id
                        """).query(Long.class).single();
        given(gateway.chat(any()))
                .willAnswer(call -> new LlmResponse(
                        callId, answers.removeFirst(), "llama3.2", 1800, 120, BigDecimal.ZERO, Duration.ofSeconds(20)));
    }

    @Test
    void answersFromTheSourcesAndCitesThem() {
        answers.add("""
                {"kind": "ANSWER", "body": "The environment variable wins, as explained in #101.", "citations": [101]}""");

        ReplyDraft draft = drafter.draft(REPO, 500);

        assertThat(draft.status()).isEqualTo(Status.DRAFT);
        assertThat(draft.kind()).isEqualTo(ReplyKind.ANSWER);
        assertThat(draft.body()).isEqualTo("The environment variable wins, as explained in #101.");
        assertThat(draft.citations()).containsExactly(101);
        assertThat(draft.sources()).containsExactly(101, 102); // nearest first, as the model saw them
        assertThat(draft.callId()).isEqualTo(callId);
        assertThat(draft.model()).isEqualTo("llama3.2");
        assertThat(draft.promptVersion()).isEqualTo("v1");
        assertThat(draft.attempts()).isEqualTo(1);
        assertThat(storedRows()).isZero(); // draft() only drafts; draftAndSave() also stores
    }

    @Test
    void asksForWhatIsMissingWhenTheSourcesDontAnswer() {
        answers.add("""
                {"kind": "NEEDS_INFO", "body": "Which Spring Boot version do you use?", "citations": []}""");

        ReplyDraft draft = drafter.draft(REPO, 500);

        assertThat(draft.kind()).isEqualTo(ReplyKind.NEEDS_INFO);
        assertThat(draft.citations()).isEmpty();
    }

    @Test
    void retriesOnceWithTheErrorWhenACitationIsMadeUp() {
        answers.add("{\"kind\": \"ANSWER\", \"body\": \"See #999.\", \"citations\": [999]}");
        answers.add("{\"kind\": \"ANSWER\", \"body\": \"See #102.\", \"citations\": [102]}");

        ReplyDraft draft = drafter.draft(REPO, 500);

        assertThat(draft.status()).isEqualTo(Status.DRAFT);
        assertThat(draft.citations()).containsExactly(102);
        assertThat(draft.attempts()).isEqualTo(2);
        ArgumentCaptor<LlmRequest> requests = ArgumentCaptor.forClass(LlmRequest.class);
        verify(gateway, times(2)).chat(requests.capture());
        assertThat(requests.getAllValues().getLast().user())
                .contains("Your previous answer was not valid: citation #999 is not one of the sources.");
    }

    @Test
    void givesUpAfterTheRetry() {
        answers.add("{\"kind\": \"ANSWER\", \"body\": \"See #999.\", \"citations\": [999]}");
        answers.add("I can't help with that.");

        ReplyDraft draft = drafter.draft(REPO, 500);

        assertThat(draft.status()).isEqualTo(Status.INVALID_OUTPUT);
        assertThat(draft.error()).isEqualTo("the answer contains no JSON object");
        assertThat(draft.kind()).isNull();
        assertThat(draft.body()).isNull();
        assertThat(draft.attempts()).isEqualTo(2);
    }

    @Test
    void redirectsAQuestionToStackOverflowWithoutAskingTheModel() {
        given(triage.find(REPO, 500)).willReturn(Optional.of(classifiedAs(Category.QUESTION)));

        ReplyDraft draft = drafter.draft(REPO, 500);

        assertThat(draft.status()).isEqualTo(Status.DRAFT);
        assertThat(draft.kind()).isEqualTo(ReplyKind.STACK_OVERFLOW);
        assertThat(draft.body()).isEqualTo(StackOverflowReply.BODY).contains("https://stackoverflow.com/");
        assertThat(draft.promptVersion()).isEqualTo(StackOverflowReply.VERSION);
        assertThat(draft.callId()).isNull();
        assertThat(draft.attempts()).isZero();
        verify(gateway, never()).chat(any());
        verifyNoInteractions(knowledge);
    }

    @Test
    void draftsFromTheSourcesForAnIssueThatWasNeverClassified() {
        given(triage.find(REPO, 500)).willReturn(Optional.empty());
        answers.add("{\"kind\": \"ANSWER\", \"body\": \"See #101.\", \"citations\": [101]}");

        assertThat(drafter.draft(REPO, 500).kind()).isEqualTo(ReplyKind.ANSWER);
    }

    @Test
    void storesTheDraftWithWhatItWasMadeFrom() {
        answers.add("{\"kind\": \"ANSWER\", \"body\": \"See #101.\", \"citations\": [101]}");

        drafter.draftAndSave(REPO, 500);

        assertThat(jdbc.sql("""
                        SELECT d.status || '|' || d.kind || '|' || d.body_markdown
                               || '|' || array_to_string(d.citations, ',') || '|' || array_to_string(d.sources, ',')
                               || '|' || d.prompt_version || '|' || d.model || '|' || d.attempts
                               || '|' || (d.llm_call_id = :callId) || '|' || (d.content_hash = i.content_hash)
                        FROM reply_draft d JOIN issue i ON i.id = d.issue_id
                        """).param("callId", callId).query(String.class).single())
                .isEqualTo("DRAFT|ANSWER|See #101.|101|101,102|v1|llama3.2|1|true|true");
    }

    @Test
    void storesAnInvalidAnswerWithItsErrorAndATemplateWithoutACall() {
        answers.add("no JSON");
        answers.add("still no JSON");
        drafter.draftAndSave(REPO, 500);
        given(triage.find(REPO, 500)).willReturn(Optional.of(classifiedAs(Category.QUESTION)));
        drafter.draftAndSave(REPO, 500);

        assertThat(jdbc.sql("""
                        SELECT status || '|' || coalesce(kind, '-') || '|' || coalesce(error, '-')
                               || '|' || coalesce(llm_call_id::text, '-') || '|' || attempts
                        FROM reply_draft ORDER BY id
                        """).query(String.class).list())
                .containsExactly(
                        "INVALID_OUTPUT|-|the answer contains no JSON object|" + callId + "|2",
                        "DRAFT|STACK_OVERFLOW|-|-|0");
    }

    @Test
    void draftsAsWhenTheIssueWasOpenedForTheEvalAndStoresNothing() {
        // The reply eval (P7.4) drafts for past issues, so it may use only the answers that existed back then.
        KnowledgeSource earlier = source(102, "Check the active profile.");
        given(knowledge.findSourcesAsWhenOpened(REPO, 500, ReplyDraftService.SOURCES))
                .willReturn(List.of(earlier));
        answers.add("{\"kind\": \"ANSWER\", \"body\": \"See #102.\", \"citations\": [102]}");

        DraftWithSources drafted = drafter.draftAsWhenOpened(REPO, 500);

        assertThat(drafted.draft().status()).isEqualTo(Status.DRAFT);
        assertThat(drafted.draft().sources()).containsExactly(102);
        assertThat(drafted.sources()).containsExactly(earlier); // with their answers, for the judge
        verify(knowledge, never()).findSources(any(), anyInt(), anyInt());
        assertThat(storedRows()).isZero();
    }

    @Test
    void refusesAnIssueThatIsNotStored() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> drafter.draft(REPO, 999))
                .withMessage("Issue #999 is not stored");
    }

    private int storedRows() {
        return jdbc.sql("SELECT count(*) FROM reply_draft").query(Integer.class).single();
    }

    private static KnowledgeSource source(int number, String answer) {
        return new KnowledgeSource(
                number,
                "Issue #" + number,
                "https://github.com/spring-projects/spring-boot/issues/" + number,
                answer,
                0.8);
    }

    private static TriagedIssueDetail classifiedAs(Category category) {
        TriagedIssueDetail.Result result = new TriagedIssueDetail.Result(
                1, category, false, 0.9, "Reason.", TriageStatus.NEEDS_REVIEW, null, "llama3.2", "v1", 1, NOW);
        return new TriagedIssueDetail(
                500,
                "server.port is ignored",
                "server.port=9090 has no effect.",
                "https://github.com/spring-projects/spring-boot/issues/500",
                List.of(),
                null,
                List.of(result));
    }
}
