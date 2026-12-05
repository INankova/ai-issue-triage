package io.github.inankova.triage.web;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.inankova.triage.replies.ReplySource;
import io.github.inankova.triage.web.ReplyPanel.Part;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * How the reply panel shows a draft's text (ROADMAP P7.3): as the Markdown it is, with every {@code #number} of a
 * source turned into a link that the server builds from the stored issue, never from the model's text.
 */
class ReplyPanelTests {

    private static final List<ReplySource> SOURCES = List.of(
            new ReplySource(101, "SERVER_PORT wins", "https://github.com/spring-projects/spring-boot/issues/101", true),
            new ReplySource(102, "Tomcat on 8080", "https://github.com/spring-projects/spring-boot/issues/102", false),
            new ReplySource(103, null, null, true)); // no longer stored, so there is no link to give

    @Test
    void linksEachSourceTheBodyMentions() {
        assertThat(ReplyPanel.parts("As explained in #101 and #102.", SOURCES))
                .containsExactly(
                        new Part("As explained in ", null),
                        new Part("#101", "https://github.com/spring-projects/spring-boot/issues/101"),
                        new Part(" and ", null),
                        new Part("#102", "https://github.com/spring-projects/spring-boot/issues/102"),
                        new Part(".", null));
    }

    @Test
    void leavesOtherNumbersAsText() {
        // #1012 is not #101 followed by a 2, and #999 and #103 have no link.
        assertThat(ReplyPanel.parts("See #1012, #999 or #103.", SOURCES))
                .containsExactly(new Part("See #1012, #999 or #103.", null));
    }

    @Test
    void aBodyWithoutNumbersIsOnePart() {
        assertThat(ReplyPanel.parts("Which version do you use?", SOURCES))
                .containsExactly(new Part("Which version do you use?", null));
        assertThat(ReplyPanel.parts("#101", SOURCES))
                .containsExactly(new Part("#101", "https://github.com/spring-projects/spring-boot/issues/101"));
    }

    @Test
    void anInvalidAnswerHasNoText() {
        assertThat(ReplyPanel.parts(null, SOURCES)).isEmpty();
    }
}
