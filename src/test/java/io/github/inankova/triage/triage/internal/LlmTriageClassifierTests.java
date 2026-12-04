package io.github.inankova.triage.triage.internal;

import static io.github.inankova.triage.issues.Category.BUG;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import io.github.inankova.triage.issues.Category;
import io.github.inankova.triage.llm.LlmEmbeddings;
import io.github.inankova.triage.llm.LlmException;
import io.github.inankova.triage.llm.LlmGateway;
import io.github.inankova.triage.llm.LlmRequest;
import io.github.inankova.triage.llm.LlmResponse;
import io.github.inankova.triage.triage.TriageExample;
import io.github.inankova.triage.triage.TriageOutcome;
import io.github.inankova.triage.triage.TriageOutcome.InvalidOutput;
import io.github.inankova.triage.triage.TriageOutcome.Valid;
import io.github.inankova.triage.triage.TriageResult;
import jakarta.validation.Validation;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.junit.jupiter.api.Test;

/** One retry that includes the error, then {@code INVALID_OUTPUT} (DESIGN §8.4, ROADMAP P3.3). */
class LlmTriageClassifierTests {

    private static final String GOOD = "{\"category\": \"BUG\", \"regression\": true, \"confidence\": 0.9, "
            + "\"rationale\": \"Startup fails after an upgrade.\"}";

    private static final String OUT_OF_RANGE = "{\"category\": \"BUG\", \"regression\": true, \"confidence\": 9, "
            + "\"rationale\": \"Startup fails after an upgrade.\"}";

    /** A gateway that answers with the scripted texts in order and remembers every request. */
    private static final class ScriptedGateway implements LlmGateway {

        private final Deque<String> answers;

        private final List<LlmRequest> requests = new ArrayList<>();

        ScriptedGateway(String... answers) {
            this.answers = new ArrayDeque<>(List.of(answers));
        }

        @Override
        public LlmResponse chat(LlmRequest request) {
            requests.add(request);
            long callId = requests.size(); // call 1, call 2, ...
            return new LlmResponse(
                    callId, answers.removeFirst(), "llama3.2", 700, 60, BigDecimal.ZERO, Duration.ofSeconds(7));
        }

        @Override
        public LlmEmbeddings embed(String purpose, List<String> texts) {
            throw new UnsupportedOperationException("classification doesn't embed");
        }
    }

    @Test
    void acceptsAValidFirstAnswer() {
        ScriptedGateway gateway = new ScriptedGateway(GOOD);

        TriageOutcome outcome = classifier(gateway).classify("Startup fails", "Stack trace below");

        assertThat(outcome)
                .isEqualTo(new Valid(
                        new TriageResult(BUG, true, 0.9, "Startup fails after an upgrade."), 1, "llama3.2", "v1", 1));
        assertThat(gateway.requests).hasSize(1);
        assertThat(gateway.requests.getFirst().user()).contains("<title>Startup fails</title>");
    }

    @Test
    void retriesOnceWithTheErrorAndAcceptsTheSecondAnswer() {
        ScriptedGateway gateway = new ScriptedGateway(OUT_OF_RANGE, GOOD);

        TriageOutcome outcome = classifier(gateway).classify("Startup fails", "Stack trace below");

        assertThat(outcome).isInstanceOfSatisfying(Valid.class, valid -> {
            assertThat(valid.callId()).isEqualTo(2); // the call that produced the result
            assertThat(valid.attempts()).isEqualTo(2);
        });
        LlmRequest retry = gateway.requests.get(1);
        assertThat(retry.system()).isEqualTo(gateway.requests.getFirst().system());
        assertThat(retry.user())
                .startsWith(gateway.requests.getFirst().user())
                .contains("confidence must be between 0.0 and 1.0");
    }

    @Test
    void givesUpAfterTheRetryWithInvalidOutput() {
        ScriptedGateway gateway = new ScriptedGateway("I think it is a bug.", OUT_OF_RANGE, GOOD);

        TriageOutcome outcome = classifier(gateway).classify("Startup fails", "Stack trace below");

        assertThat(outcome)
                .isEqualTo(new InvalidOutput("confidence must be between 0.0 and 1.0", 2, "llama3.2", "v1", 2));
        assertThat(gateway.requests).hasSize(2); // one retry, never a third call
        assertThat(gateway.requests.get(1).user()).contains("the answer contains no JSON object");
    }

    @Test
    void letsAFailedModelCallThrough() {
        LlmGateway down = mock(LlmGateway.class);
        given(down.chat(any()))
                .willThrow(new LlmException("LLM call #1 failed: Connection refused", 1, new IllegalStateException()));

        assertThatExceptionOfType(LlmException.class)
                .isThrownBy(() -> classifier(down).classify("Startup fails", "Stack trace below"));
    }

    @Test
    void sendsTheOutputSchemaWithEveryAttemptByDefault() {
        ScriptedGateway gateway = new ScriptedGateway(OUT_OF_RANGE, GOOD);

        classifier(gateway).classify("Startup fails", "Stack trace below");

        assertThat(gateway.requests)
                .extracting(LlmRequest::outputSchema)
                .containsExactly(TriageOutputSchema.JSON, TriageOutputSchema.JSON);
    }

    @Test
    void sendsNoSchemaWhenStructuredOutputIsOff() {
        ScriptedGateway gateway = new ScriptedGateway(GOOD);

        classifier(gateway, new TriageProperties("v1", null, false)).classify("Startup fails", "Stack trace below");

        assertThat(gateway.requests.getFirst().outputSchema()).isNull();
    }

    @Test
    void sendsTheExamplesWithEveryAttempt() {
        // Prompt v4 with dynamic few-shot examples (P5.6): the retry must show the same examples.
        ScriptedGateway gateway = new ScriptedGateway(OUT_OF_RANGE, GOOD);
        List<TriageExample> examples = List.of(new TriageExample(Category.BUG, "Context fails to load", "NPE"));

        classifier(gateway, new TriageProperties("v4", null, null))
                .classify("Startup fails", "Stack trace below", examples);

        assertThat(gateway.requests)
                .extracting(LlmRequest::user)
                .allMatch(user -> user.startsWith("<examples>\n<example category=\"BUG\">"));
    }

    @Test
    void namesThePromptVersionInUse() {
        assertThat(classifier(new ScriptedGateway()).promptVersion()).isEqualTo("v1");
    }

    private static LlmTriageClassifier classifier(LlmGateway gateway) {
        return classifier(gateway, new TriageProperties("v1", null, null));
    }

    private static LlmTriageClassifier classifier(LlmGateway gateway, TriageProperties properties) {
        return new LlmTriageClassifier(
                gateway,
                new TriageAnswerParser(Validation.buildDefaultValidatorFactory().getValidator()),
                properties);
    }
}
