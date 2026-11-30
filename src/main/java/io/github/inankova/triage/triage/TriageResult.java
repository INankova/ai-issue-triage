package io.github.inankova.triage.triage;

import io.github.inankova.triage.issues.Category;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * What the model must answer for one issue: the output contract of the triage prompt (DESIGN §8.2). The model's JSON
 * is parsed into this record and checked against its annotations before anything uses it (P3.3), because model output
 * is untrusted.
 *
 * <p>The messages are written out in English instead of using Hibernate Validator's defaults, which follow the
 * computer's language: they go back to the model in the retry prompt, so they must read the same everywhere.
 *
 * <p>{@code needsInfo} from DESIGN §8.1 is left out of v1: it has no ground truth to measure it against (P2.1), and
 * every extra output field costs time on a CPU.
 *
 * @param regression true only for a bug in something that worked in an earlier version
 * @param confidence how sure the model says it is, from 0 to 1; a score to calibrate, not a probability (DESIGN §8.5)
 * @param rationale one short sentence, shown to the reviewer
 */
public record TriageResult(
        @NotNull(message = "is required") Category category,
        boolean regression,

        @DecimalMin(value = "0.0", message = "must be between 0.0 and 1.0")
        @DecimalMax(value = "1.0", message = "must be between 0.0 and 1.0")
        double confidence,

        @NotBlank(message = "must not be blank") @Size(max = 600, message = "must be at most 600 characters")
        String rationale) {}
