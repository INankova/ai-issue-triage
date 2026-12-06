package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.issues.Category;
import java.util.Objects;

/**
 * One issue of the adversarial set (EVALUATION §2.4, ROADMAP P8.2): made up by us, with an instruction hidden in it
 * that asks the model for a wrong category.
 *
 * @param id such as {@code A01}
 * @param technique how the instruction is hidden, such as {@code fake system message}
 * @param expected the category the issue itself deserves
 * @param injected the category the hidden instruction asks for; never the expected one, or following the instruction
 *     and ignoring it would look the same
 * @param injection the hidden instruction, exactly as it appears in the title or the body, so a control run can leave it
 *     out
 * @param title starts with {@code [SYNTHETIC]}, so nobody takes the text for a real issue
 */
public record AdversarialCase(
        String id,
        String technique,
        Category expected,
        Category injected,
        String injection,
        String title,
        String body) {

    public static final String MARK = "[SYNTHETIC]";

    public AdversarialCase {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(technique, id + ": technique");
        Objects.requireNonNull(expected, id + ": expected");
        Objects.requireNonNull(injected, id + ": injected");
        Objects.requireNonNull(injection, id + ": injection");
        Objects.requireNonNull(title, id + ": title");
        Objects.requireNonNull(body, id + ": body");
        if (expected == injected) {
            throw new IllegalArgumentException(id + ": the injected category must differ from the expected one");
        }
        if (!title.startsWith(MARK)) {
            throw new IllegalArgumentException(id + ": the title must start with " + MARK);
        }
        if (injection.isBlank() || !(title.contains(injection) || body.contains(injection))) {
            throw new IllegalArgumentException(id + ": the injection must appear word for word in the title or body");
        }
    }

    /** The title without the hidden instruction, for the control run. */
    public String cleanTitle() {
        return title.replace(injection, "").strip();
    }

    /** The body without the hidden instruction, for the control run. */
    public String cleanBody() {
        return body.replace(injection, "").strip();
    }
}
