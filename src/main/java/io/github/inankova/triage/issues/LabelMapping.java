package io.github.inankova.triage.issues;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Turns Spring Boot's labels into our ground truth (DESIGN §8.1, ROADMAP P2.1).
 *
 * <p>When an issue carries labels of several categories, the first matching rule wins. The order was checked against
 * the real conflicts in DATA §4: questions are usually also labelled invalid (322 issues), and the precedence keeps
 * them as QUESTION.
 *
 * <p>Two decisions from P2.1: {@code needsInfo} is postponed after v1, because its label is removed once feedback
 * arrives; and {@code for: external-project} maps to nothing, because a valid report for another project is not an
 * invalid one.
 */
public final class LabelMapping {

    /** Highest precedence first. */
    private static final List<Rule> RULES = List.of(
            new Rule(Category.QUESTION, Set.of("for: stackoverflow")),
            new Rule(Category.INVALID, Set.of("status: invalid")),
            new Rule(Category.DOCUMENTATION, Set.of("type: documentation", "type: wiki-documentation")),
            new Rule(Category.BUG, Set.of("type: bug", "type: regression")),
            new Rule(Category.ENHANCEMENT, Set.of("type: enhancement")));

    private static final String REGRESSION = "type: regression";

    private LabelMapping() {}

    /**
     * The ground truth for an issue with these labels, or empty if none of them names a category. Such issues are left
     * out of the classification evaluation (EVALUATION §2.1).
     */
    public static Optional<GroundTruth> groundTruthOf(Collection<String> labels) {
        return RULES.stream()
                .filter(rule -> rule.matches(labels))
                .findFirst()
                .map(rule -> new GroundTruth(
                        rule.category(), rule.category() == Category.BUG && labels.contains(REGRESSION)));
    }

    /** A category and the labels that point to it. */
    private record Rule(Category category, Set<String> labels) {

        boolean matches(Collection<String> issueLabels) {
            return issueLabels.stream().anyMatch(labels::contains);
        }
    }
}
