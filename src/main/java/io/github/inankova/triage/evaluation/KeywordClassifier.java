package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.issues.Category;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * B1, the keyword-rules baseline (EVALUATION §4): a few regular expressions per category, the kind of rules a
 * maintainer could write in an afternoon. An LLM is only worth its cost if it beats them.
 *
 * <p>It checks the title first, because the title is the shortest summary of what the issue is about, then the body
 * without its HTML comments (GitHub hides those; the issue template lives there). Within a text the rules are checked
 * in order and the first match wins. With no match it falls back to the most common train category.
 *
 * <p>The rules were written before the first run and are not tuned on the test set (EVALUATION §5). The confidences
 * are made up: only their order matters for the coverage curve, and a title match is the strongest signal.
 */
public final class KeywordClassifier implements Classifier {

    static final double TITLE_CONFIDENCE = 0.7;

    static final double BODY_CONFIDENCE = 0.5;

    static final double FALLBACK_CONFIDENCE = 0.3;

    private static final Pattern HTML_COMMENT = Pattern.compile("<!--.*?-->", Pattern.DOTALL);

    /** A category and the words that suggest it. */
    private record Rule(Category category, Pattern keywords) {

        Rule(Category category, String regex) {
            this(category, Pattern.compile(regex, Pattern.CASE_INSENSITIVE));
        }
    }

    /** Checked in this order. QUESTION comes first because a question often mentions an exception or the docs. */
    private static final List<Rule> RULES = List.of(
            new Rule(
                    Category.QUESTION,
                    "\\bhow (?:do|can|should) (?:i|we|you)\\b|\\bis (?:it|there) (?:possible|a way)\\b"),
            new Rule(Category.DOCUMENTATION, "\\b(?:docs?|document\\w*|javadoc|typo|reference guide)\\b"),
            // No word boundary before "exception", so that NullPointerException and friends match too.
            new Rule(Category.BUG, "exception|stack ?trace|\\bnpe\\b"),
            new Rule(
                    Category.ENHANCEMENT,
                    "\\b(?:add support|support for|would be nice|feature request|provide a way|consider adding)\\b"));

    private final Category fallback;

    /** @param fallback the category to predict when no keyword matches: the most common train category */
    public KeywordClassifier(Category fallback) {
        this.fallback = fallback;
    }

    @Override
    public String name() {
        return "B1-keywords";
    }

    @Override
    public Prediction classify(IssueText issue) {
        Optional<Category> fromTitle = firstMatch(issue.title());
        if (fromTitle.isPresent()) {
            return new Prediction(fromTitle.get(), TITLE_CONFIDENCE);
        }
        Optional<Category> fromBody =
                firstMatch(HTML_COMMENT.matcher(issue.body()).replaceAll(""));
        return fromBody.map(category -> new Prediction(category, BODY_CONFIDENCE))
                .orElse(new Prediction(fallback, FALLBACK_CONFIDENCE));
    }

    private static Optional<Category> firstMatch(String text) {
        return RULES.stream()
                .filter(rule -> rule.keywords().matcher(text).find())
                .map(Rule::category)
                .findFirst();
    }
}
