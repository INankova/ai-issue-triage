package io.github.inankova.triage.triage.internal;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Prepares an issue's title and body for the triage prompt (DESIGN §8.3). Reading the prompt is the slowest part of a
 * local model's work, so the body is made shorter without losing what the issue is about. And because issue text is
 * untrusted (CLAUDE.md), it can never close or open the delimiters the prompt puts around it.
 */
final class PromptInput {

    /** About 750 tokens. In the dev split, 25 of 200 bodies are longer once their HTML comments are gone. */
    static final int MAX_BODY_CHARS = 3000;

    /** A code block longer than this keeps only its first and last lines: usually a stack trace or a log. */
    static final int LONG_BLOCK_LINES = 20;

    static final int KEEP_FIRST_LINES = 10;

    static final int KEEP_LAST_LINES = 5;

    /**
     * A few-shot example's body (P5.6) only has to show what kind of issue it is, and several examples share one
     * prompt, so it is cut much shorter than the issue's.
     */
    static final int MAX_EXAMPLE_BODY_CHARS = 500;

    /** GitHub doesn't show HTML comments, and the issue template lives in them. */
    private static final Pattern HTML_COMMENT = Pattern.compile("<!--.*?-->", Pattern.DOTALL);

    /** Two or more blank lines in a row. */
    private static final Pattern BLANK_LINES = Pattern.compile("\n(?:[ \t]*\n){2,}");

    /**
     * The start of one of our own tags, such as {@code </issue>}, {@code <TITLE>} or {@code <example}, but not
     * {@code <bodyguard>}.
     */
    private static final Pattern DELIMITER_TAG =
            Pattern.compile("<(?=/?(?:issue|title|body|examples?)\\b)", Pattern.CASE_INSENSITIVE);

    private PromptInput() {}

    /** The title on one line, unable to break out of its delimiters. */
    static String title(String raw) {
        if (raw == null) {
            return "";
        }
        return neutralizeDelimiters(raw.replaceAll("\\s*\\R\\s*", " ").strip());
    }

    /**
     * The body without HTML comments, with long code blocks and runs of blank lines shortened, cut to
     * {@value #MAX_BODY_CHARS} characters, and unable to break out of its delimiters.
     */
    static String body(String raw) {
        return body(raw, MAX_BODY_CHARS);
    }

    /** {@link #body(String)} for a few-shot example: the same, but cut to {@value #MAX_EXAMPLE_BODY_CHARS}. */
    static String exampleBody(String raw) {
        return body(raw, MAX_EXAMPLE_BODY_CHARS);
    }

    private static String body(String raw, int maxChars) {
        if (raw == null) {
            return "";
        }
        String text = raw.replace("\r\n", "\n");
        text = HTML_COMMENT.matcher(text).replaceAll("");
        text = shortenCodeBlocks(text);
        text = BLANK_LINES.matcher(text).replaceAll("\n\n");
        text = cut(text.strip(), maxChars);
        return neutralizeDelimiters(text); // last, so that cutting can't split an "&lt;"
    }

    /** Goes through the lines; inside a ``` fence it collects the block and shortens it when the fence closes. */
    private static String shortenCodeBlocks(String text) {
        List<String> result = new ArrayList<>();
        List<String> block = null; // the lines of the open code block, or null outside one
        for (String line : text.split("\n", -1)) {
            boolean fence = line.strip().startsWith("```");
            if (block == null) {
                result.add(line);
                if (fence) {
                    block = new ArrayList<>();
                }
            } else if (fence) {
                result.addAll(shortened(block));
                result.add(line);
                block = null;
            } else {
                block.add(line);
            }
        }
        if (block != null) { // a block that was never closed runs to the end
            result.addAll(shortened(block));
        }
        return String.join("\n", result);
    }

    private static List<String> shortened(List<String> block) {
        if (block.size() <= LONG_BLOCK_LINES) {
            return block;
        }
        List<String> kept = new ArrayList<>(block.subList(0, KEEP_FIRST_LINES));
        kept.add("[... " + (block.size() - KEEP_FIRST_LINES - KEEP_LAST_LINES) + " lines omitted ...]");
        kept.addAll(block.subList(block.size() - KEEP_LAST_LINES, block.size()));
        return kept;
    }

    /** Cuts at the last line break before the limit, or mid-line if there is none in the second half. */
    private static String cut(String text, int maxChars) {
        if (text.length() <= maxChars) {
            return text;
        }
        int end = text.lastIndexOf('\n', maxChars);
        if (end < maxChars / 2) {
            end = maxChars;
        }
        return text.substring(0, end) + "\n[... rest of the issue omitted ...]";
    }

    /** Writes the "<" of our own tags as "&lt;", so "</issue>" inside an issue can't end it early. */
    private static String neutralizeDelimiters(String text) {
        return DELIMITER_TAG.matcher(text).replaceAll("&lt;");
    }
}
