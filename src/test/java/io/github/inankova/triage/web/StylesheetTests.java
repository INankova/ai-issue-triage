package io.github.inankova.triage.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

/**
 * Guards rules in {@code app.css} that fixed a layout defect. These tests read the stylesheet's text: they can't see the
 * page, so each defect was first measured in a browser.
 */
class StylesheetTests {

    @Test
    void letsAMaintainersLabelWrapInsideItsColumn() throws IOException {
        // On #52924, "status: pending-design-work" ran past the decision panel's right edge at 1280 px: chips don't
        // wrap, and the Maintainers column is about 150 px wide. Labels are free text, so theirs may wrap, also where a
        // label has no space or hyphen to break at.
        assertThat(rule(".small .chip")).contains("white-space: normal").contains("overflow-wrap: anywhere");
    }

    /** The declarations of the rule whose selector is exactly {@code selector}. */
    private static String rule(String selector) throws IOException {
        String css = new ClassPathResource("static/css/app.css").getContentAsString(StandardCharsets.UTF_8);
        int start = css.indexOf("\n" + selector + " {");
        assertThat(start).as("a rule for %s", selector).isNotNegative();
        return css.substring(start, css.indexOf('}', start));
    }
}
