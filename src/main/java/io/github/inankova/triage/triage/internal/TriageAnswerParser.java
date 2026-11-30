package io.github.inankova.triage.triage.internal;

import io.github.inankova.triage.issues.Category;
import io.github.inankova.triage.triage.TriageResult;
import io.github.inankova.triage.triage.internal.ParsedAnswer.Parsed;
import io.github.inankova.triage.triage.internal.ParsedAnswer.Rejected;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Turns the model's answer into a checked {@link TriageResult}, or says exactly what is wrong with it (DESIGN §8.4).
 * Model output is untrusted, so nothing is assumed: the JSON may be missing, broken, incomplete or out of range.
 *
 * <p>The checks run in this order, and the first stage that fails gives the error:
 *
 * <ol>
 *   <li>find the JSON object: the text from the first {@code {} to the last {@code }}, which also skips a Markdown
 *       code fence or a sentence around it;
 *   <li>read it as JSON with the four expected fields, ignoring any others;
 *   <li>check that no field is missing and the category is one of the five;
 *   <li>check the Bean Validation rules on {@link TriageResult}, such as the confidence range.
 * </ol>
 */
@Component
class TriageAnswerParser {

    /** The fields in the order the prompt lists them; errors follow the same order. */
    private static final List<String> FIELDS = List.of("category", "regression", "confidence", "rationale");

    /** Long errors are cut, because they go back to the model in the retry prompt. */
    private static final int MAX_ERROR_LENGTH = 300;

    private static final JsonMapper JSON = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES) // a model may add fields, such as needsInfo
            .build();

    /**
     * The fields as the model wrote them. Boxed types, so that a missing field is {@code null} instead of
     * {@code false} or {@code 0.0}.
     */
    record RawAnswer(String category, Boolean regression, Double confidence, String rationale) {}

    private final Validator validator;

    TriageAnswerParser(Validator validator) {
        this.validator = validator;
    }

    ParsedAnswer parse(String answer) {
        int start = answer.indexOf('{');
        int end = answer.lastIndexOf('}');
        if (start < 0 || end < start) {
            return new Rejected("the answer contains no JSON object");
        }
        RawAnswer raw;
        try {
            raw = JSON.readValue(answer.substring(start, end + 1), RawAnswer.class);
        } catch (JacksonException e) {
            return rejected("the answer is not valid JSON: " + e.getOriginalMessage());
        }

        List<String> missing = missingFields(raw);
        if (!missing.isEmpty()) {
            return new Rejected("missing fields: " + String.join(", ", missing));
        }
        Category category;
        try {
            category = Category.valueOf(raw.category().strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return rejected("category must be BUG, ENHANCEMENT, DOCUMENTATION, QUESTION or INVALID, not \""
                    + raw.category() + "\"");
        }

        TriageResult result = new TriageResult(category, raw.regression(), raw.confidence(), raw.rationale());
        String problems = validator.validate(result).stream()
                .sorted(Comparator.comparingInt(violation -> FIELDS.indexOf(field(violation))))
                .map(violation -> field(violation) + " " + violation.getMessage())
                .distinct()
                .collect(Collectors.joining("; "));
        return problems.isEmpty() ? new Parsed(result) : rejected(problems);
    }

    private static List<String> missingFields(RawAnswer raw) {
        List<String> missing = new ArrayList<>();
        if (raw.category() == null) {
            missing.add("category");
        }
        if (raw.regression() == null) {
            missing.add("regression");
        }
        if (raw.confidence() == null) {
            missing.add("confidence");
        }
        if (raw.rationale() == null) {
            missing.add("rationale");
        }
        return missing;
    }

    private static String field(ConstraintViolation<TriageResult> violation) {
        return violation.getPropertyPath().toString();
    }

    private static Rejected rejected(String error) {
        return new Rejected(error.length() <= MAX_ERROR_LENGTH ? error : error.substring(0, MAX_ERROR_LENGTH));
    }
}
