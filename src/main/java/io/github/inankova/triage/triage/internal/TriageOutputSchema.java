package io.github.inankova.triage.triage.internal;

/**
 * The JSON Schema of a triage answer: the shape of {@link io.github.inankova.triage.triage.TriageResult} (P3.6).
 *
 * <p>Sent with each request when {@code triage.classification.structured-output} is on. Ollama then only lets the
 * model produce JSON that fits: every field present, the rationale in quotes, the category one of the five. In the v1
 * runs on dev-50, 30% of the first answers were invalid JSON, mostly a rationale without quotes. The parser still checks
 * every answer, because a provider may ignore the schema and the confidence range isn't always enforced.
 */
final class TriageOutputSchema {

    /** The fields in the order the prompt lists them; Ollama writes them in this order too. */
    static final String JSON = """
            {
              "type": "object",
              "properties": {
                "category": {"type": "string", "enum": ["BUG", "ENHANCEMENT", "DOCUMENTATION", "QUESTION", "INVALID"]},
                "regression": {"type": "boolean"},
                "confidence": {"type": "number", "minimum": 0, "maximum": 1},
                "rationale": {"type": "string"}
              },
              "required": ["category", "regression", "confidence", "rationale"]
            }""";

    private TriageOutputSchema() {}
}
