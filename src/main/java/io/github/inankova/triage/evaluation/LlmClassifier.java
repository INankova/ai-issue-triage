package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.llm.LlmException;
import io.github.inankova.triage.triage.TriageClassifier;
import io.github.inankova.triage.triage.TriageExample;
import io.github.inankova.triage.triage.TriageOutcome.InvalidOutput;
import io.github.inankova.triage.triage.TriageOutcome.Valid;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The language model as a {@link Classifier}, so the eval runner measures it exactly like the baselines (ROADMAP P3.6).
 * It goes through the same {@link TriageClassifier} the app uses, prompt, validation and retry included, but saves
 * nothing to {@code triage_result}: an eval run is a measurement, not triage work for the review queue.
 *
 * <p>With a train pool it asks with dynamic few-shot examples (P5.6): the train-pool issues most like the one being
 * classified, with the category their maintainers gave them.
 */
public final class LlmClassifier implements Classifier {

    private static final Logger log = LoggerFactory.getLogger(LlmClassifier.class);

    private final TriageClassifier triage;

    /** Where the examples come from, or {@code null} for none. */
    private final TrainPool pool;

    private final int examples;

    /** Zero-shot: the prompt alone. */
    public LlmClassifier(TriageClassifier triage) {
        this(triage, null, 0);
    }

    /** Few-shot: each issue gets the {@code examples} train-pool issues most similar to it. */
    public LlmClassifier(TriageClassifier triage, TrainPool pool, int examples) {
        this.triage = triage;
        this.pool = pool;
        this.examples = examples;
    }

    /**
     * For example {@code LLM-v1-schema}, {@code LLM-v1} without structured output, or {@code LLM-v4-schema-4shot} with
     * four examples, so reports and the experiment log say which setup was measured. The model is in the report too,
     * read from the logged calls.
     */
    @Override
    public String name() {
        return "LLM-" + triage.promptVersion() + (triage.structuredOutput() ? "-schema" : "")
                + (examples > 0 ? "-" + examples + "shot" : "");
    }

    @Override
    public Prediction classify(IssueText issue) {
        try {
            return switch (triage.classify(issue.title(), issue.body(), examplesFor(issue))) {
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

    private List<TriageExample> examplesFor(IssueText issue) {
        if (pool == null || examples == 0) {
            return List.of();
        }
        return pool.nearest(issue, examples).stream()
                .map(neighbour -> new TriageExample(
                        neighbour.example().category(),
                        neighbour.example().title(),
                        neighbour.example().body()))
                .toList();
    }
}
