package io.github.inankova.triage.replies.internal;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.inankova.triage.replies.ReplyKind;
import io.github.inankova.triage.replies.internal.ReplyParser.Invalid;
import io.github.inankova.triage.replies.internal.ReplyParser.Parsed;
import io.github.inankova.triage.replies.internal.ReplyParser.Valid;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Checking a drafted reply (ROADMAP P7.2). Model output is untrusted (CLAUDE.md): every citation must come from the
 * sources the model was shown, and the body may point at nothing else.
 */
class ReplyParserTests {

    /** The sources the model was shown, nearest first. */
    private static final List<Integer> SOURCES = List.of(101, 102);

    @Test
    void acceptsAnAnswerThatCitesTheSourcesItMentions() {
        Parsed parsed = ReplyParser.parse("""
                Here is the reply:
                {"kind": "ANSWER", "body": "This is expected, as explained in #101 and #102.", "citations": [101, 102]}
                """, SOURCES);

        assertThat(parsed)
                .isEqualTo(new Valid(
                        ReplyKind.ANSWER, "This is expected, as explained in #101 and #102.", List.of(101, 102)));
    }

    @Test
    void acceptsAQuestionForMissingInformation() {
        Parsed parsed = ReplyParser.parse("""
                {"kind": "NEEDS_INFO", "body": "Which Spring Boot version do you use?", "citations": []}""", SOURCES);

        assertThat(parsed)
                .isEqualTo(new Valid(ReplyKind.NEEDS_INFO, "Which Spring Boot version do you use?", List.of()));
    }

    @Test
    void rejectsACitationThatIsNotOneOfTheSources() {
        assertThat(ReplyParser.parse(answer("ANSWER", "See #999.", "[999]"), SOURCES))
                .isEqualTo(new Invalid("citation #999 is not one of the sources"));
    }

    @Test
    void rejectsAnIssueNumberInTheBodyThatIsNotCited() {
        // A number in the body is a reference a reader would follow, so it must be a checked citation too.
        assertThat(ReplyParser.parse(answer("ANSWER", "See #101, and #555 too.", "[101]"), SOURCES))
                .isEqualTo(new Invalid("#555 in the body is not in citations"));
    }

    @Test
    void rejectsACitationTheBodyNeverMentions() {
        assertThat(ReplyParser.parse(answer("ANSWER", "See #101.", "[101, 102]"), SOURCES))
                .isEqualTo(new Invalid("citation #102 is not mentioned in the body"));
    }

    @Test
    void rejectsAnAnswerWithoutCitations() {
        assertThat(ReplyParser.parse(answer("ANSWER", "Set the property to false.", "[]"), SOURCES))
                .isEqualTo(new Invalid("an ANSWER must cite at least one source"));
    }

    @Test
    void rejectsLinks() {
        // A model can make up a link as easily as an issue number; the page adds the links of the cited sources.
        assertThat(ReplyParser.parse(
                        answer("ANSWER", "See #101 and https://docs.spring.io/made-up-page.", "[101]"), SOURCES))
                .isEqualTo(new Invalid("the body must not contain links; cite sources as #number"));
    }

    @Test
    void rejectsANeedsInfoReplyThatCitesSourcesOrAsksNothing() {
        assertThat(ReplyParser.parse(answer("NEEDS_INFO", "Which version? See #101.", "[101]"), SOURCES))
                .isEqualTo(new Invalid("a NEEDS_INFO reply cites no sources"));
        assertThat(ReplyParser.parse(answer("NEEDS_INFO", "Please share more details.", "[]"), SOURCES))
                .isEqualTo(new Invalid("a NEEDS_INFO reply must ask at least one question"));
    }

    @Test
    void rejectsAnUnknownKindAnEmptyBodyOrMissingCitations() {
        assertThat(ReplyParser.parse(answer("STACK_OVERFLOW", "Ask on Stack Overflow?", "[]"), SOURCES))
                .isEqualTo(new Invalid("kind must be ANSWER or NEEDS_INFO"));
        assertThat(ReplyParser.parse(answer("ANSWER", " ", "[101]"), SOURCES))
                .isEqualTo(new Invalid("body must be the reply"));
        assertThat(ReplyParser.parse("{\"kind\": \"ANSWER\", \"body\": \"See #101.\"}", SOURCES))
                .isEqualTo(new Invalid("citations must be an array of issue numbers"));
        assertThat(ReplyParser.parse(answer("ANSWER", "See #101.", "[\"101\"]"), SOURCES))
                .isEqualTo(new Invalid("citations must be an array of issue numbers"));
    }

    @Test
    void rejectsABodyThatIsTooLong() {
        String body = "See #101. " + "x".repeat(ReplyParser.MAX_BODY_CHARS);

        assertThat(ReplyParser.parse(answer("ANSWER", body, "[101]"), SOURCES))
                .isEqualTo(new Invalid("body is longer than " + ReplyParser.MAX_BODY_CHARS + " characters"));
    }

    @Test
    void rejectsAnAnswerWithoutJson() {
        assertThat(ReplyParser.parse("I can't help with that.", SOURCES))
                .isEqualTo(new Invalid("the answer contains no JSON object"));
        assertThat(ReplyParser.parse("{\"kind\": ", SOURCES))
                .isEqualTo(new Invalid("the answer contains no JSON object"));
        assertThat(ReplyParser.parse("{\"kind\": \"ANSWER\",}", SOURCES))
                .isEqualTo(new Invalid("the answer contains no JSON object that can be read"));
    }

    private static String answer(String kind, String body, String citations) {
        return "{\"kind\": \"" + kind + "\", \"body\": \"" + body + "\", \"citations\": " + citations + "}";
    }
}
