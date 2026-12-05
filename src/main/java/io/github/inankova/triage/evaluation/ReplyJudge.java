package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.llm.LlmGateway;
import io.github.inankova.triage.llm.LlmRequest;
import io.github.inankova.triage.llm.LlmResponse;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The LLM judge of the reply eval (ROADMAP P7.4, EVALUATION §3.4): it scores a drafted reply against the sources and
 * the maintainers' real answer. It can ask a bigger model than the one that drafted, so a model doesn't grade its own
 * work. Its answer is model output too, so it is checked, with one retry after an invalid answer, as in triage.
 */
public final class ReplyJudge {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final LlmGateway gateway;

    private final ReplyJudgePrompt prompt;

    private final String model;

    /** @param model such as {@code llama3.1:8b}, or {@code null} for the configured model */
    public ReplyJudge(LlmGateway gateway, String promptVersion, String model) {
        this.gateway = gateway;
        this.prompt = ReplyJudgePrompt.load(promptVersion);
        this.model = model;
    }

    /**
     * The judge's verdict on one reply.
     *
     * @param scores {@code null} when the judge's answer stayed invalid after the retry
     * @param rationale the judge's explanation, or {@code null}; it may quote issue text, so it stays out of the repo
     * @param error why the last answer was invalid, or {@code null}
     */
    public record Verdict(ReplyScores scores, String rationale, String error, int attempts) {}

    /** The judge's answer, checked or rejected with the reason; the reason goes into the retry. */
    sealed interface Parsed permits Valid, Invalid {}

    record Valid(ReplyScores scores, String rationale) implements Parsed {}

    record Invalid(String error) implements Parsed {}

    public String promptVersion() {
        return prompt.version();
    }

    /** @throws io.github.inankova.triage.llm.LlmException if the model can't be reached */
    public Verdict judge(ReplyToJudge reply) {
        Parsed parsed = parse(ask(prompt.request(reply)).text());
        int attempts = 1;
        if (parsed instanceof Invalid(String error)) {
            parsed = parse(ask(prompt.retryRequest(reply, error)).text());
            attempts = 2;
        }
        return switch (parsed) {
            case Valid(ReplyScores scores, String rationale) -> new Verdict(scores, rationale, null, attempts);
            case Invalid(String error) -> new Verdict(null, null, error, attempts);
        };
    }

    private LlmResponse ask(LlmRequest request) {
        return gateway.chat(model == null ? request : request.withModel(model));
    }

    /** Reads the first JSON object in the answer: three booleans and a rationale. */
    static Parsed parse(String answer) {
        int start = answer.indexOf('{');
        int end = answer.lastIndexOf('}');
        if (start < 0 || end < start) {
            return new Invalid("the answer contains no JSON object");
        }
        JsonNode json;
        try {
            json = JSON.readTree(answer.substring(start, end + 1));
        } catch (JacksonException e) {
            return new Invalid("the answer contains no JSON object that can be read");
        }
        for (String criterion : new String[] {"grounded", "correct", "appropriate"}) {
            if (!json.path(criterion).isBoolean()) {
                return new Invalid(criterion + " must be true or false");
            }
        }
        if (!json.path("rationale").isString()) {
            return new Invalid("rationale must be text");
        }
        ReplyScores scores = new ReplyScores(
                json.path("grounded").asBoolean(),
                json.path("correct").asBoolean(),
                json.path("appropriate").asBoolean());
        return new Valid(scores, json.path("rationale").asString().strip());
    }
}
