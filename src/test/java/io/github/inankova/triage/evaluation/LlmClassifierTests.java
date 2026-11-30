package io.github.inankova.triage.evaluation;

import static io.github.inankova.triage.issues.Category.BUG;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.inankova.triage.llm.LlmException;
import io.github.inankova.triage.triage.TriageClassifier;
import io.github.inankova.triage.triage.TriageOutcome;
import io.github.inankova.triage.triage.TriageOutcome.InvalidOutput;
import io.github.inankova.triage.triage.TriageOutcome.Valid;
import io.github.inankova.triage.triage.TriageResult;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/** The language model as a classifier the eval runner can measure (EVALUATION §7, ROADMAP P3.6). */
class LlmClassifierTests {

    private static final TriageResult BUG_RESULT = new TriageResult(BUG, true, 0.9, "Startup fails.");

    /** A triage classifier that gives whatever the supplier gives, using prompt v2. */
    private record FakeTriage(Supplier<TriageOutcome> outcome, boolean structuredOutput) implements TriageClassifier {

        FakeTriage(Supplier<TriageOutcome> outcome) {
            this(outcome, true);
        }

        @Override
        public TriageOutcome classify(String title, String body) {
            return outcome.get();
        }

        @Override
        public String promptVersion() {
            return "v2";
        }
    }

    @Test
    void isNamedAfterThePromptVersionAndWhetherTheSchemaIsSent() {
        assertThat(classifier(() -> null).name()).isEqualTo("LLM-v2-schema");
        assertThat(new LlmClassifier(new FakeTriage(() -> null, false)).name()).isEqualTo("LLM-v2");
    }

    @Test
    void passesOnAValidAnswerAndWhetherItNeededTheRetry() {
        assertThat(classify(() -> new Valid(BUG_RESULT, 1, "llama3.2", "v2", 1)))
                .isEqualTo(new Prediction(BUG, 0.9, OutputCheck.VALID));
        assertThat(classify(() -> new Valid(BUG_RESULT, 2, "llama3.2", "v2", 2)))
                .isEqualTo(new Prediction(BUG, 0.9, OutputCheck.VALID_AFTER_RETRY));
    }

    @Test
    void givesNoAnswerForInvalidOutput() {
        assertThat(classify(() -> new InvalidOutput("the answer contains no JSON object", 2, "llama3.2", "v2", 2)))
                .isEqualTo(Prediction.noAnswer(OutputCheck.INVALID));
    }

    @Test
    void givesNoAnswerForAFailedCallInsteadOfStoppingTheRun() {
        assertThat(classify(() -> {
                    throw new LlmException("LLM call #7 failed: timeout", 7, new IllegalStateException());
                }))
                .isEqualTo(Prediction.noAnswer(OutputCheck.CALL_FAILED));
    }

    private static Prediction classify(Supplier<TriageOutcome> outcome) {
        return classifier(outcome).classify(new IssueText("Startup fails", "Stack trace below"));
    }

    private static LlmClassifier classifier(Supplier<TriageOutcome> outcome) {
        return new LlmClassifier(new FakeTriage(outcome));
    }
}
