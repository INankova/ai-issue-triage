package io.github.inankova.triage.similarity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** The text an issue is embedded from: title and the start of the body, without noise (DESIGN §9, ROADMAP P5.1). */
class EmbeddingTextTests {

    @Test
    void isTheTitleThenTheBody() {
        assertThat(EmbeddingText.of("  Startup fails  ", "The app doesn't start.\r\n"))
                .isEqualTo("Startup fails\n\nThe app doesn't start.");
    }

    @Test
    void isTheTitleAloneWithoutABody() {
        assertThat(EmbeddingText.of("Startup fails", null)).isEqualTo("Startup fails");
        assertThat(EmbeddingText.of("Startup fails", "  \n ")).isEqualTo("Startup fails");
    }

    @Test
    void leavesOutTheIssueTemplatesHtmlComments() {
        // GitHub issue templates explain each section in comments the reporter often leaves in.
        String body = """
                <!--
                Thanks for raising an issue! Please describe the problem.
                -->
                The port setting is ignored.""";

        assertThat(EmbeddingText.of("Port ignored", body)).isEqualTo("Port ignored\n\nThe port setting is ignored.");
    }

    @Test
    void keepsOnlyTheStartOfALongCodeBlock() {
        String code = lines("line", 12);
        String body = "Here is my config:\n```yaml\n" + code + "\n```\nIt fails.";

        assertThat(EmbeddingText.of("Config", body))
                .isEqualTo("Config\n\nHere is my config:\n```yaml\n" + lines("line", 5) + "\n[7 more lines]\n```\n"
                        + "It fails.");
    }

    @Test
    void keepsOnlyTheFirstFramesOfAStackTrace() {
        String frames = IntStream.rangeClosed(1, 10)
                .mapToObj(i -> "\tat org.example.App.method" + i + "(App.java:" + i + ")")
                .collect(Collectors.joining("\n"));
        String body = "java.lang.IllegalStateException: boom\n" + frames + "\nThat's all.";

        assertThat(EmbeddingText.of("Boom", body))
                .isEqualTo("Boom\n\njava.lang.IllegalStateException: boom\n"
                        + "\tat org.example.App.method1(App.java:1)\n"
                        + "\tat org.example.App.method2(App.java:2)\n"
                        + "\tat org.example.App.method3(App.java:3)\n"
                        + "\t[7 more frames]\n"
                        + "That's all.");
    }

    @Test
    void shortensWhatRunsToTheEndOfTheBody() {
        // A trace or an unclosed code block at the very end must be shortened too.
        String frames = IntStream.rangeClosed(1, 5)
                .mapToObj(i -> "at org.example.App.method" + i + "(App.java:" + i + ")")
                .collect(Collectors.joining("\n"));

        assertThat(EmbeddingText.of("Trace", frames)).endsWith("method3(App.java:3)\n\t[2 more frames]");
        assertThat(EmbeddingText.of("Code", "```\n" + lines("line", 8))).endsWith("line5\n[3 more lines]");
    }

    @Test
    void joinsRunsOfBlankLines() {
        assertThat(EmbeddingText.of("Gaps", "First.\n\n\n\n\nSecond.")).isEqualTo("Gaps\n\nFirst.\n\nSecond.");
    }

    @Test
    void cutsTheBodyAt2000Characters() {
        String body = "word ".repeat(1_000); // 5,000 characters

        String text = EmbeddingText.of("Long", body);

        assertThat(text).startsWith("Long\n\nword word");
        assertThat(text.length() - "Long\n\n".length()).isLessThanOrEqualTo(EmbeddingText.MAX_BODY_CHARS);
    }

    /** "line1\nline2\n…" up to {@code count}. */
    private static String lines(String prefix, int count) {
        return IntStream.rangeClosed(1, count).mapToObj(i -> prefix + i).collect(Collectors.joining("\n"));
    }
}
