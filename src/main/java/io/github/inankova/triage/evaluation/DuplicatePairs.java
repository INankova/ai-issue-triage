package io.github.inankova.triage.evaluation;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the original of a duplicate issue in its comments, following EVALUATION §2.3 (ROADMAP P2.4).
 *
 * <ol>
 *   <li>Rule 1, any author: "duplicate of #N" (or "duplicate by", in any case) or a link to another Spring Boot issue.
 *   <li>Rule 2, maintainers only: any other "#N" reference.
 * </ol>
 *
 * <p>A candidate counts only if it is a known issue (not a pull request, not outside our data) created before the
 * duplicate, which also keeps the direction right. Rule 1 is tried on every comment before rule 2, because it is the
 * more reliable one; within a rule, the first valid reference in reading order wins.
 */
public final class DuplicatePairs {

    private static final Pattern DUPLICATE_OF = Pattern.compile("(?i)duplicate (?:of|by) #(\\d+)");

    private static final Pattern ISSUE_LINK = Pattern.compile("github\\.com/spring-projects/spring-boot/issues/(\\d+)");

    private static final Pattern REFERENCE = Pattern.compile("#(\\d+)");

    /** GitHub's author associations for people with write access to the repository. */
    private static final Set<String> MAINTAINERS = Set.of("MEMBER", "OWNER", "COLLABORATOR");

    private static final Comparator<DuplicatePair> BY_DUPLICATE = Comparator.comparingInt(DuplicatePair::duplicate);

    private DuplicatePairs() {}

    /**
     * The pair for one duplicate, or empty if no comment names a usable original.
     *
     * @param knownIssues the issues an original may be, with their creation times; the caller leaves out noise
     */
    public static Optional<DuplicatePair> find(
            int duplicate, Instant duplicateCreatedAt, List<CommentText> comments, Map<Integer, Instant> knownIssues) {
        for (CommentText comment : comments) {
            for (int number : references(comment.body(), DUPLICATE_OF, ISSUE_LINK)) {
                if (isEarlierIssue(number, duplicate, duplicateCreatedAt, knownIssues)) {
                    return Optional.of(new DuplicatePair(duplicate, number, DuplicateRule.DUPLICATE_OF));
                }
            }
        }
        for (CommentText comment : comments) {
            if (!MAINTAINERS.contains(comment.authorAssociation())) {
                continue;
            }
            for (int number : references(comment.body(), REFERENCE)) {
                if (isEarlierIssue(number, duplicate, duplicateCreatedAt, knownIssues)) {
                    return Optional.of(new DuplicatePair(duplicate, number, DuplicateRule.MAINTAINER_REFERENCE));
                }
            }
        }
        return Optional.empty();
    }

    /** A reproducible random sample for the hand check, sorted by duplicate number; all pairs if there are fewer. */
    public static List<DuplicatePair> sample(List<DuplicatePair> pairs, int size, long seed) {
        List<DuplicatePair> shuffled =
                new ArrayList<>(pairs.stream().sorted(BY_DUPLICATE).toList());
        Collections.shuffle(shuffled, new Random(seed));
        return shuffled.subList(0, Math.min(size, shuffled.size())).stream()
                .sorted(BY_DUPLICATE)
                .toList();
    }

    private static boolean isEarlierIssue(
            int number, int duplicate, Instant duplicateCreatedAt, Map<Integer, Instant> known) {
        Instant created = known.get(number);
        return number != duplicate && created != null && created.isBefore(duplicateCreatedAt);
    }

    /** The issue numbers the patterns find in a comment, pattern by pattern, in reading order. */
    private static List<Integer> references(String body, Pattern... patterns) {
        List<Integer> numbers = new ArrayList<>();
        if (body == null) {
            return numbers;
        }
        for (Pattern pattern : patterns) {
            Matcher matcher = pattern.matcher(body);
            while (matcher.find()) {
                numbers.add(Integer.parseInt(matcher.group(1)));
            }
        }
        return numbers;
    }
}
