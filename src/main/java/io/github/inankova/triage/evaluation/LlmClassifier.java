package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.llm.LlmException;
import io.github.inankova.triage.triage.TriageClassifier;
import io.github.inankova.triage.triage.TriageOutcome.InvalidOutput;
import io.github.inankova.triage.triage.TriageOutcome.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The language model as a {@link Classifier}, so the eval runner measures it exactly like the baselines (ROADMAP P3.6).
 * It goes through the same {@link TriageClassifier} the app uses, prompt, validation and retry included, but saves
 * nothing to {@code triage_result}: an eval run is a measurement, not triage work for the review queue.
 */
public final class LlmClassifier implements Classifier {

    private static final Logger log = LoggerFactory.getLogger(LlmClassifier.class);

    private final TriageClassifier triage;

    public LlmClassifier(TriageClassifier triage) {
        this.triage = triage;
    }

    /**
     * For example {@code LLM-v1-schema}, or {@code LLM-v1} without structured output, so reports and the experiment log
     * say which setup was measured. The model is in the report too, read from the logged calls.
     */
    @Override
    public String name() {
        return "LLM-" + triage.promptVersion() + (triage.structuredOutput() ? "-schema" : "");
    }

    @Override
    public Prediction classify(IssueText issue) {
        try {
            return switch (triage.classify(issue.title(), issue.body())) {
                case Valid valid ->
                    new Prediction(
                            valid.result().category(),
                            valid.result().confidence(),
                            valid.attempts() == 1 ? OutputCheck.VALID : OutputCheck.VALID_AFTER_RETRY);
                case InvalidOutput invalid -> Prediction.noAnswer(OutputCheck.INVALID);
            };
        } catch (LlmException e) {
            // One failed call shouldn't throw away an hour-long run; the report counts it as no answer.
            log.warn("No answer for an issue: {}", e.getMessage());
            return Prediction.noAnswer(OutputCheck.CALL_FAILED);
        }
    }
}
