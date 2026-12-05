package io.github.inankova.triage.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import io.github.inankova.triage.evaluation.ReplyJudge.Invalid;
import io.github.inankova.triage.evaluation.ReplyJudge.Valid;
import io.github.inankova.triage.evaluation.ReplyJudge.Verdict;
import io.github.inankova.triage.llm.LlmGateway;
import io.github.inankova.triage.llm.LlmRequest;
import io.github.inankova.triage.llm.LlmResponse;
import io.github.inankova.triage.replies.ReplyKind;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * The LLM judge of the reply eval (ROADMAP P7.4, EVALUATION §3.4), with the model stubbed. Its answer is model output
 * too, so it is checked like any other (CLAUDE.md), with one retry.
 */
class ReplyJudgeTests {

    private static final ReplyToJudge REPLY = new ReplyToJudge(
            500,
            "server.port is ignored",
            "server.port=9090 has no effect.",
            ReplyKind.NEEDS_INFO,
            "Which Spring Boot version do you use?",
            List.of(),
            "Your environment sets SERVER_PORT.");

    private final LlmGateway gateway = mock(LlmGateway.class);

    /** The answers the stubbed judge gives, one per call. */
    private final Deque<String> answers = new ArrayDeque<>();

    ReplyJudgeTests() {
        given(gateway.chat(any()))
                .willAnswer(call -> new LlmResponse(
                        7L, answers.removeFirst(), "llama3.1:8b", 2000, 60, BigDecimal.ZERO, Duration.ofSeconds(30)));
    }

    @Test
    void readsTheThreeScoresAndTheRationale() {
        assertThat(ReplyJudge.parse("""
                        Here is my verdict:
                        {"rationale": "It asks for the version only.", "grounded": true, "correct": false,
                         "appropriate": true}"""))
                .isEqualTo(new Valid(new ReplyScores(true, false, true), "It asks for the version only."));
    }

    @Test
    void refusesAnswersThatAreNotThreeBooleansAndARationale() {
        assertThat(ReplyJudge.parse("The reply is fine.")).isEqualTo(new Invalid("the answer contains no JSON object"));
        assertThat(ReplyJudge.parse("{\"rationale\": \"x\", \"grounded\": true, \"correct\": true"))
                .isEqualTo(new Invalid("the answer contains no JSON object"));
        assertThat(ReplyJudge.parse(
                        "{\"rationale\": \"x\", \"grounded\": \"yes\", \"correct\": true, \"appropriate\": true}"))
                .isEqualTo(new Invalid("grounded must be true or false"));
        assertThat(ReplyJudge.parse("{\"rationale\": \"x\", \"grounded\": true, \"appropriate\": true}"))
                .isEqualTo(new Invalid("correct must be true or false"));
        assertThat(ReplyJudge.parse("{\"grounded\": true, \"correct\": true, \"appropriate\": 1}"))
                .isEqualTo(new Invalid("appropriate must be true or false"));
        assertThat(ReplyJudge.parse("{\"grounded\": true, \"correct\": true, \"appropriate\": true}"))
                .isEqualTo(new Invalid("rationale must be text"));
    }

    @Test
    void asksTheChosenModelAndRetriesOnceWithTheError() {
        answers.add("{\"rationale\": \"x\", \"grounded\": \"yes\", \"correct\": true, \"appropriate\": true}");
        answers.add("{\"rationale\": \"Generic.\", \"grounded\": true, \"correct\": false, \"appropriate\": true}");

        Verdict verdict = new ReplyJudge(gateway, "v1", "llama3.1:8b").judge(REPLY);

        assertThat(verdict.scores()).isEqualTo(new ReplyScores(true, false, true));
        assertThat(verdict.rationale()).isEqualTo("Generic.");
        assertThat(verdict.error()).isNull();
        assertThat(verdict.attempts()).isEqualTo(2);
        ArgumentCaptor<LlmRequest> requests = ArgumentCaptor.forClass(LlmRequest.class);
        verify(gateway, times(2)).chat(requests.capture());
        assertThat(requests.getAllValues()).allSatisfy(request -> {
            assertThat(request.model()).isEqualTo("llama3.1:8b");
            assertThat(request.purpose()).isEqualTo("reply-judge");
        });
        assertThat(requests.getAllValues().getLast().user())
                .contains("Your previous answer was not valid: grounded must be true or false.");
    }

    @Test
    void givesUpAfterTheRetry() {
        answers.add("Fine.");
        answers.add("Still fine.");

        Verdict verdict = new ReplyJudge(gateway, "v1", null).judge(REPLY);

        assertThat(verdict.scores()).isNull();
        assertThat(verdict.error()).isEqualTo("the answer contains no JSON object");
        assertThat(verdict.attempts()).isEqualTo(2);
    }

    @Test
    void usesTheConfiguredModelWhenNoneIsChosen() {
        answers.add("{\"rationale\": \"Fine.\", \"grounded\": true, \"correct\": true, \"appropriate\": true}");

        new ReplyJudge(gateway, "v1", null).judge(REPLY);

        ArgumentCaptor<LlmRequest> request = ArgumentCaptor.forClass(LlmRequest.class);
        verify(gateway).chat(request.capture());
        assertThat(request.getValue().model()).isNull();
    }
}
