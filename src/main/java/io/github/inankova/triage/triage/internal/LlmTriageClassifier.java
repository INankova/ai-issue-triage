package io.github.inankova.triage.triage.internal;

import io.github.inankova.triage.llm.LlmGateway;
import io.github.inankova.triage.llm.LlmRequest;
import io.github.inankova.triage.llm.LlmResponse;
import io.github.inankova.triage.triage.TriageClassifier;
import io.github.inankova.triage.triage.TriageOutcome;
import io.github.inankova.triage.triage.TriageOutcome.InvalidOutput;
import io.github.inankova.triage.triage.TriageOutcome.Valid;
import io.github.inankova.triage.triage.internal.ParsedAnswer.Parsed;
import io.github.inankova.triage.triage.internal.ParsedAnswer.Rejected;
import org.springframework.stereotype.Component;

/**
 * Classifies an issue through the {@link LlmGateway} (DESIGN §8.4): it sends the prompt and checks the answer. If the
 * answer is invalid, it asks once more, telling the model what was wrong. If that answer is invalid too, the outcome is
 * {@link InvalidOutput} and a human decides. Every call, the retry included, is logged by the gateway.
 */
@Component
class LlmTriageClassifier implements TriageClassifier {

    /** The first try and one retry. More retries cost time and rarely fix a model that is wrong twice. */
    static final int MAX_ATTEMPTS = 2;

    private final LlmGateway gateway;

    private final TriageAnswerParser parser;

    private final TriagePrompt prompt;

    LlmTriageClassifier(LlmGateway gateway, TriageAnswerParser parser, TriageProperties properties) {
        this.gateway = gateway;
        this.parser = parser;
        this.prompt = TriagePrompt.load(properties.promptVersion());
    }

    @Override
    public TriageOutcome classify(String title, String body) {
        String error = null;
        LlmResponse response = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            LlmRequest request = attempt == 1 ? prompt.request(title, body) : prompt.retryRequest(title, body, error);
            response = gateway.chat(request);
            switch (parser.parse(response.text())) {
                case Parsed parsed -> {
                    return new Valid(parsed.result(), response.callId(), response.model(), prompt.version(), attempt);
                }
                case Rejected rejected -> error = rejected.error();
            }
        }
        return new InvalidOutput(error, response.callId(), response.model(), prompt.version(), MAX_ATTEMPTS);
    }
}
