package io.github.inankova.triage.similarity;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * The text an issue is embedded from (DESIGN §9, ROADMAP P5.1): the title, a blank line, then the start of the body
 * without the noise that makes unrelated issues look alike. Issue templates add the same HTML comments to every issue,
 * and long logs and stack traces are mostly the same framework lines.
 *
 * <ul>
 *   <li>HTML comments ({@code <!-- ... -->}) are removed;
 *   <li>a code block between {@code ```} fences keeps its first {@value #CODE_LINES_KEPT} lines;
 *   <li>a run of stack-trace lines ({@code at com.example.Type.method(Type.java:12)}) keeps its first
 *       {@value #FRAMES_KEPT};
 *   <li>runs of blank lines become one, and the body is cut after {@value #MAX_BODY_CHARS} characters.
 * </ul>
 *
 * <p>The numbers are a starting point; the retrieval eval (P5.4) can tune them.
 */
public final class EmbeddingText {

    /** About 400–500 tokens, near what all-MiniLM-L6-v2 reads before it cuts the rest off. */
    static final int MAX_BODY_CHARS = 2_000;

    static final int CODE_LINES_KEPT = 5;

    static final int FRAMES_KEPT = 3;

    private static final Pattern HTML_COMMENT = Pattern.compile("<!--.*?-->", Pattern.DOTALL);

    private static final Pattern STACK_FRAME = Pattern.compile("\\s*at [\\w$.<>]+\\(.*\\)\\s*");

    private static final Pattern BLANK_LINES = Pattern.compile("\n{3,}");

    private EmbeddingText() {}

    public static String of(String title, String body) {
        String cleaned = body == null ? "" : clean(body);
        if (cleaned.length() > MAX_BODY_CHARS) {
            cleaned = cleaned.substring(0, MAX_BODY_CHARS);
        }
        cleaned = cleaned.strip();
        return cleaned.isEmpty() ? title.strip() : title.strip() + "\n\n" + cleaned;
    }

    private static String clean(String body) {
        String text = HTML_COMMENT.matcher(body.replace("\r\n", "\n")).replaceAll("");
        List<String> kept = new ArrayList<>();
        boolean inCode = false;
        int codeLines = 0; // lines seen in the current code block
        int frames = 0; // stack-trace lines seen in the current run
        for (String line : text.split("\n", -1)) {
            if (line.strip().startsWith("```")) {
                if (inCode) {
                    addSkippedCode(kept, codeLines);
                }
                inCode = !inCode;
                codeLines = 0;
                kept.add(line);
            } else if (inCode) {
                codeLines++;
                if (codeLines <= CODE_LINES_KEPT) {
                    kept.add(line);
                }
            } else if (STACK_FRAME.matcher(line).matches()) {
                frames++;
                if (frames <= FRAMES_KEPT) {
                    kept.add(line);
                }
            } else {
                addSkippedFrames(kept, frames);
                frames = 0;
                kept.add(line);
            }
        }
        // A code block that is never closed, or a trace at the very end, is shortened as well.
        if (inCode) {
            addSkippedCode(kept, codeLines);
        }
        addSkippedFrames(kept, frames);
        return BLANK_LINES.matcher(String.join("\n", kept)).replaceAll("\n\n");
    }

    private static void addSkippedCode(List<String> kept, int codeLines) {
        if (codeLines > CODE_LINES_KEPT) {
            kept.add("[" + (codeLines - CODE_LINES_KEPT) + " more lines]");
        }
    }

    private static void addSkippedFrames(List<String> kept, int frames) {
        if (frames > FRAMES_KEPT) {
            kept.add("\t[" + (frames - FRAMES_KEPT) + " more frames]");
        }
    }
}
