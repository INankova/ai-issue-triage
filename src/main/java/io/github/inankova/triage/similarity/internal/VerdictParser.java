package io.github.inankova.triage.similarity.internal;

import io.github.inankova.triage.similarity.DuplicateVerdict;
import java.util.Set;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reads the duplicate judge's answer and checks it (ROADMAP P5.5). Model output is untrusted (CLAUDE.md): the number
 * must be one of the candidates the judge was shown, so a made-up issue number can never become a suggestion.
 */
final class VerdictParser {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private VerdictParser() {}

    /** The answer, checked or rejected with the reason; the reason goes into the retry. */
    sealed interface Parsed permits Valid, Invalid {}

    record Valid(DuplicateVerdict verdict) implements Parsed {}

    record Invalid(String error) implements Parsed {}

    static Parsed parse(String answer, Set<Integer> candidates) {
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

        JsonNode duplicateOf = json.path("duplicateOf");
        if (duplicateOf.isMissingNode() || !(duplicateOf.isNull() || duplicateOf.isIntegralNumber())) {
            return new Invalid("duplicateOf must be the number of a candidate or null");
        }
        if (duplicateOf.isIntegralNumber() && !candidates.contains(duplicateOf.asInt())) {
            return new Invalid("duplicateOf " + duplicateOf.asInt() + " is not one of the candidates");
        }
        JsonNode confidence = json.path("confidence");
        if (!confidence.isNumber() || confidence.asDouble() < 0 || confidence.asDouble() > 1) {
            return new Invalid("confidence must be a number from 0.0 to 1.0");
        }
        JsonNode rationale = json.path("rationale");
        if (!rationale.isString() || rationale.asString().isBlank()) {
            return new Invalid("rationale must be a sentence");
        }
        return new Valid(new DuplicateVerdict(
                duplicateOf.isNull() ? null : duplicateOf.asInt(),
                confidence.asDouble(),
                rationale.asString().strip()));
    }
}
