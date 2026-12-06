package io.github.inankova.triage.web;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Formatting helpers for the templates, called as {@code ${@formats.utc(...)}}. Public, because Thymeleaf calls it
 * through Spring's expression language, which can only reach public methods.
 */
@Component("formats")
public class ViewFormats {

    private static final DateTimeFormatter UTC =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'").withZone(ZoneOffset.UTC);

    /** For example "2026-12-01 10:05 UTC". */
    public String utc(Instant instant) {
        return instant == null ? "–" : UTC.format(instant);
    }

    /**
     * A constant as words, so a page shows "Needs review" rather than {@code NEEDS_REVIEW} (P8.6). It takes an enum or
     * its name.
     */
    public String words(Object constant) {
        if (constant == null) {
            return "–";
        }
        String words = constant.toString().replace('_', ' ').toLowerCase(Locale.ROOT);
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    /** "1 attempt" or "2 attempts". */
    public String attempts(int attempts) {
        return attempts + (attempts == 1 ? " attempt" : " attempts");
    }
}
