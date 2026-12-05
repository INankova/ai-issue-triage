package io.github.inankova.triage.replies.internal;

import io.github.inankova.triage.replies.ReplyKind;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reads a drafted reply and checks it (ROADMAP P7.2). Model output is untrusted (CLAUDE.md), so the rules make sure a
 * reply can only point at what the model was shown:
 *
 * <ul>
 *   <li>every citation is one of the sources;
 *   <li>every {@code #number} in the body is cited, and every citation appears in the body, so the two lists agree;
 *   <li>the body holds no links: a made-up link is as easy as a made-up number, and the page adds the sources' links;
 *   <li>an {@code ANSWER} cites at least one source; a {@code NEEDS_INFO} reply cites none and asks a question.
 * </ul>
 */
final class ReplyParser {

    /** About 250 words: the prompt asks for at most 150, so this only stops a runaway answer. */
    static final int MAX_BODY_CHARS = 1_500;

    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** {@code #12345}; at most 9 digits, so the number always fits in an int. */
    private static final Pattern ISSUE_REFERENCE = Pattern.compile("#(\\d{1,9})(?!\\d)");

    private static final Pattern LINK = Pattern.compile("https?://|www\\.", Pattern.CASE_INSENSITIVE);

    private ReplyParser() {}

    /** The answer, checked or rejected with the reason; the reason goes into the retry. */
    sealed interface Parsed permits Valid, Invalid {}

    record Valid(ReplyKind kind, String body, List<Integer> citations) implements Parsed {}

    record Invalid(String error) implements Parsed {}

    /** @param sources the issue numbers of the sources the model was shown */
    static Parsed parse(String answer, List<Integer> sources) {
        int start = answer.indexOf('{');
        int end = answer.lastIndexOf('}');
        if (start < 0 || end < start) {
            return new Invalid("the answer contains no JSON object");
        }
        JsonNode json;
        try {
            json = JSON.readTree(answer.substring(start, end + 1));
        } catch (JacksonException e) {
            return new Invalid("the answer contains no JSON object that can be read");
        }

        ReplyKind kind = kind(json.path("kind"));
        if (kind == null) {
            return new Invalid("kind must be ANSWER or NEEDS_INFO");
        }
        JsonNode bodyNode = json.path("body");
        if (!bodyNode.isString() || bodyNode.asString().isBlank()) {
            return new Invalid("body must be the reply");
        }
        String body = bodyNode.asString().strip();
        if (body.length() > MAX_BODY_CHARS) {
            return new Invalid("body is longer than " + MAX_BODY_CHARS + " characters");
        }
        if (LINK.matcher(body).find()) {
            return new Invalid("the body must not contain links; cite sources as #number");
        }
        List<Integer> citations = citations(json.path("citations"));
        if (citations == null) {
            return new Invalid("citations must be an array of issue numbers");
        }

        for (int citation : citations) {
            if (!sources.contains(citation)) {
                return new Invalid("citation #" + citation + " is not one of the sources");
            }
        }
        Set<Integer> mentioned = mentionedIssues(body);
        for (int number : mentioned) {
            if (!citations.contains(number)) {
                return new Invalid("#" + number + " in the body is not in citations");
            }
        }
        for (int citation : citations) {
            if (!mentioned.contains(citation)) {
                return new Invalid("citation #" + citation + " is not mentioned in the body");
            }
        }
        if (kind == ReplyKind.ANSWER && citations.isEmpty()) {
            return new Invalid("an ANSWER must cite at least one source");
        }
        if (kind == ReplyKind.NEEDS_INFO && !citations.isEmpty()) {
            return new Invalid("a NEEDS_INFO reply cites no sources");
        }
        if (kind == ReplyKind.NEEDS_INFO && !body.contains("?")) {
            return new Invalid("a NEEDS_INFO reply must ask at least one question");
        }
        return new Valid(kind, body, citations);
    }

    /** ANSWER or NEEDS_INFO; the Stack Overflow reply is never the model's to choose. */
    private static ReplyKind kind(JsonNode node) {
        if (!node.isString()) {
            return null;
        }
        return switch (node.asString()) {
            case "ANSWER" -> ReplyKind.ANSWER;
            case "NEEDS_INFO" -> ReplyKind.NEEDS_INFO;
            default -> null;
        };
    }

    /** The cited issue numbers, each once, in the order given; {@code null} if the field isn't a list of integers. */
    private static List<Integer> citations(JsonNode node) {
        if (!node.isArray()) {
            return null;
        }
        Set<Integer> numbers = new LinkedHashSet<>();
        for (JsonNode element : node) {
            if (!element.isIntegralNumber()) {
                return null;
            }
            numbers.add(element.asInt());
        }
        return new ArrayList<>(numbers);
    }

    /** Every {@code #number} in the body, each once. */
    private static Set<Integer> mentionedIssues(String body) {
        Set<Integer> numbers = new LinkedHashSet<>();
        Matcher matcher = ISSUE_REFERENCE.matcher(body);
        while (matcher.find()) {
            numbers.add(Integer.parseInt(matcher.group(1)));
        }
        return numbers;
    }
}
