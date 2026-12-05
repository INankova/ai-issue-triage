package io.github.inankova.triage.shared;

/** Text from GitHub on its way into PostgreSQL. */
public final class PostgresText {

    /** The character U+0000. */
    private static final String NUL = "\u0000";

    private PostgresText() {}

    /**
     * The text without NUL characters, which PostgreSQL's {@code text} type can't store ("invalid byte sequence for
     * encoding UTF8: 0x00"). GitHub accepts them, for example in pasted terminal output, and a reader never sees them.
     * Every writer of text from GitHub passes it through here.
     */
    public static String withoutNul(String text) {
        return text == null ? null : text.replace(NUL, "");
    }
}
