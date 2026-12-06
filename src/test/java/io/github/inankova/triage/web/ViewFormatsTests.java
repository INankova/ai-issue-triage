package io.github.inankova.triage.web;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.inankova.triage.triage.TriageStatus;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** The templates' formatting helpers (ROADMAP P4.1, P8.6). */
class ViewFormatsTests {

    private final ViewFormats formats = new ViewFormats();

    @Test
    void writesAnInstantInUtcToTheMinute() {
        assertThat(formats.utc(Instant.parse("2026-12-01T10:05:59Z"))).isEqualTo("2026-12-01 10:05 UTC");
        assertThat(formats.utc(null)).isEqualTo("–");
    }

    @Test
    void writesAConstantAsWords() {
        assertThat(formats.words(TriageStatus.NEEDS_REVIEW)).isEqualTo("Needs review");
        assertThat(formats.words(TriageStatus.INVALID_OUTPUT)).isEqualTo("Invalid output");
        assertThat(formats.words("DRAFT")).isEqualTo("Draft");
        assertThat(formats.words(null)).isEqualTo("–");
    }

    @Test
    void countsAttemptsInTheSingularOrThePlural() {
        assertThat(formats.attempts(1)).isEqualTo("1 attempt");
        assertThat(formats.attempts(2)).isEqualTo("2 attempts");
    }
}
