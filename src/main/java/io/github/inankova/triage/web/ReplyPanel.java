package io.github.inankova.triage.web;

import io.github.inankova.triage.replies.ReplySource;
import io.github.inankova.triage.replies.StoredReply;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * What the reply panel of the issue page shows (ROADMAP P7.3, template {@code issues/reply.html}).
 *
 * @param number the issue's number, for the forms' addresses
 * @param reply the newest draft, or {@code null} while none was made
 * @param body the draft's text in parts, so the page can link each source the body mentions
 * @param error a message for the reviewer when drafting failed, or {@code null}
 */
record ReplyPanel(int number, StoredReply reply, List<Part> body, String error) {

    /** A {@code #number}, as the reply parser reads it: up to nine digits, and no digit right after. */
    private static final Pattern ISSUE_REFERENCE = Pattern.compile("#(\\d{1,9})(?!\\d)");

    /**
     * A piece of the draft's text.
     *
     * @param href the GitHub page of the source this piece names, or {@code null} for plain text
     */
    record Part(String text, String href) {}

    static ReplyPanel of(int number, Optional<StoredReply> reply, String error) {
        List<Part> body = reply.map(stored -> parts(stored.draft().body(), stored.sources()))
                .orElse(List.of());
        return new ReplyPanel(number, reply.orElse(null), body, error);
    }

    /**
     * Splits the text at each {@code #number} of a source. The link is the source's stored GitHub page, so model
     * output never chooses a URL; other numbers stay text. The page escapes every part.
     */
    static List<Part> parts(String body, List<ReplySource> sources) {
        if (body == null) {
            return List.of(); // invalid output has no text
        }
        Map<Integer, String> links = sources.stream()
                .filter(source -> source.htmlUrl() != null)
                .collect(Collectors.toMap(ReplySource::number, ReplySource::htmlUrl));
        List<Part> parts = new ArrayList<>();
        StringBuilder text = new StringBuilder(); // plain text since the last link
        Matcher reference = ISSUE_REFERENCE.matcher(body);
        int end = 0;
        while (reference.find()) {
            String link = links.get(Integer.parseInt(reference.group(1)));
            if (link == null) {
                continue; // not a source: it stays in the text
            }
            text.append(body, end, reference.start());
            if (!text.isEmpty()) {
                parts.add(new Part(text.toString(), null));
                text.setLength(0);
            }
            parts.add(new Part(reference.group(), link));
            end = reference.end();
        }
        text.append(body, end, body.length());
        if (!text.isEmpty()) {
            parts.add(new Part(text.toString(), null));
        }
        return List.copyOf(parts);
    }
}
