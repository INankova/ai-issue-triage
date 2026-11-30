package io.github.inankova.triage.triage.internal;

import static io.github.inankova.triage.issues.Category.BUG;
import static io.github.inankova.triage.issues.Category.QUESTION;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.inankova.triage.triage.TriageResult;
import io.github.inankova.triage.triage.internal.ParsedAnswer.Parsed;
import io.github.inankova.triage.triage.internal.ParsedAnswer.Rejected;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

/** Turning the model's answer into a checked {@link TriageResult}, or saying exactly what is wrong (ROADMAP P3.3). */
class TriageAnswerParserTests {

    private final TriageAnswerParser parser =
            new TriageAnswerParser(Validation.buildDefaultValidatorFactory().getValidator());

    private static final TriageResult BUG_RESULT =
            new TriageResult(BUG, true, 0.9, "Startup fails after an upgrade, with a stack trace.");

    @Test
    void readsAPlainJsonObject() {
        assertThat(parser.parse("""
                        {"category": "BUG", "regression": true, "confidence": 0.9,
                         "rationale": "Startup fails after an upgrade, with a stack trace."}""")).isEqualTo(new Parsed(BUG_RESULT));
    }

    @Test
    void readsJsonInsideAMarkdownCodeFence() {
        // What llama3.2 answered for the golden fixture in P3.2.
        assertThat(parser.parse("""
                        ```
                        {
                          "category": "BUG",
                          "regression": true,
                          "confidence": 0.9,
                          "rationale": "Startup fails after an upgrade, with a stack trace."
                        }
                        ```""")).isEqualTo(new Parsed(BUG_RESULT));
    }

    @Test
    void readsJsonWithTextAroundIt() {
        assertThat(parser.parse("Here is my answer: {\"category\": \"QUESTION\", \"regression\": false, "
                        + "\"confidence\": 0.6, \"rationale\": \"Asks how to do something.\"} Hope it helps."))
                .isEqualTo(new Parsed(new TriageResult(QUESTION, false, 0.6, "Asks how to do something.")));
    }

    @Test
    void acceptsACategoryInAnyCaseAndIgnoresExtraFields() {
        assertThat(parser.parse("{\"category\": \"bug\", \"regression\": true, \"confidence\": 0.9, \"rationale\": "
                        + "\"Startup fails after an upgrade, with a stack trace.\", \"needsInfo\": true}"))
                .isEqualTo(new Parsed(BUG_RESULT));
    }

    @Test
    void rejectsAnAnswerWithoutAJsonObject() {
        assertThat(parser.parse("I think this is a bug."))
                .isEqualTo(new Rejected("the answer contains no JSON object"));
        assertThat(parser.parse("")).isEqualTo(new Rejected("the answer contains no JSON object"));
    }

    @Test
    void rejectsMalformedJson() {
        assertThat(parser.parse("{\"category\": \"BUG\", \"confidence\": }"))
                .isInstanceOfSatisfying(
                        Rejected.class,
                        rejected -> assertThat(rejected.error()).startsWith("the answer is not valid JSON"));
    }

    @Test
    void rejectsAValueOfTheWrongType() {
        assertThat(
                        parser.parse(
                                "{\"category\": \"BUG\", \"regression\": false, \"confidence\": \"high\", \"rationale\": \"x\"}"))
                .isInstanceOfSatisfying(
                        Rejected.class,
                        rejected -> assertThat(rejected.error()).startsWith("the answer is not valid JSON"));
    }

    @Test
    void namesEveryMissingField() {
        assertThat(parser.parse("{\"category\": \"BUG\"}"))
                .isEqualTo(new Rejected("missing fields: regression, confidence, rationale"));
        assertThat(parser.parse("{}"))
                .isEqualTo(new Rejected("missing fields: category, regression, confidence, rationale"));
    }

    @Test
    void rejectsACategoryOutsideTheFive() {
        assertThat(
                        parser.parse(
                                "{\"category\": \"FEATURE\", \"regression\": false, \"confidence\": 0.7, \"rationale\": \"x\"}"))
                .isEqualTo(new Rejected(
                        "category must be BUG, ENHANCEMENT, DOCUMENTATION, QUESTION or INVALID, not \"FEATURE\""));
    }

    @Test
    void rejectsAConfidenceOutsideZeroToOne() {
        assertThat(parser.parse(answer("1.2", "\"Clear bug.\"")))
                .isEqualTo(new Rejected("confidence must be between 0.0 and 1.0"));
        assertThat(parser.parse(answer("-0.1", "\"Clear bug.\"")))
                .isEqualTo(new Rejected("confidence must be between 0.0 and 1.0"));
        assertThat(parser.parse(answer("1.0", "\"Clear bug.\""))).isInstanceOf(Parsed.class);
    }

    @Test
    void rejectsABlankOrTooLongRationale() {
        assertThat(parser.parse(answer("0.8", "\"  \""))).isEqualTo(new Rejected("rationale must not be blank"));
        assertThat(parser.parse(answer("0.8", "\"" + "x".repeat(601) + "\"")))
                .isEqualTo(new Rejected("rationale must be at most 600 characters"));
    }

    @Test
    void listsSeveralProblemsTogetherInFieldOrder() {
        assertThat(parser.parse(answer("7", "\"\"")))
                .isEqualTo(new Rejected("confidence must be between 0.0 and 1.0; rationale must not be blank"));
    }

    /** A BUG answer with the given raw JSON values for confidence and rationale. */
    private static String answer(String confidence, String rationale) {
        return "{\"category\": \"BUG\", \"regression\": false, \"confidence\": " + confidence + ", \"rationale\": "
                + rationale + "}";
    }
}
