package io.github.inankova.triage.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Finding the original of a duplicate from its comments (EVALUATION §2.3, ROADMAP P2.4). */
class DuplicatePairsTests {

    private static final int DUPLICATE = 500;

    private static final Instant DUPLICATE_CREATED = Instant.parse("2025-06-01T00:00:00Z");

    /** Issues we know, with their creation times: #100 and #200 are older than the duplicate, #900 is newer. */
    private static final Map<Integer, Instant> KNOWN = Map.of(
            100,
            Instant.parse("2024-01-01T00:00:00Z"),
            200,
            Instant.parse("2024-06-01T00:00:00Z"),
            900,
            Instant.parse("2025-09-01T00:00:00Z"),
            DUPLICATE,
            DUPLICATE_CREATED);

    @Test
    void findsTheOriginalNamedInADuplicateOfComment() {
        assertThat(find(comment("NONE", "Duplicate of #100"))).contains(pair(100, DuplicateRule.DUPLICATE_OF));
    }

    @Test
    void readsDuplicateOfInAnyCase() {
        assertThat(find(comment("CONTRIBUTOR", "I think this is a DUPLICATE OF #200.")))
                .contains(pair(200, DuplicateRule.DUPLICATE_OF));
    }

    @Test
    void findsTheOriginalInALinkToAnotherSpringBootIssue() {
        assertThat(find(comment("NONE", "Same as https://github.com/spring-projects/spring-boot/issues/100 I think")))
                .contains(pair(100, DuplicateRule.DUPLICATE_OF));
    }

    @Test
    void usesAPlainReferenceOnlyWhenAMaintainerWroteIt() {
        assertThat(find(comment("MEMBER", "Thanks, we're tracking this in #200")))
                .contains(pair(200, DuplicateRule.MAINTAINER_REFERENCE));
        assertThat(find(comment("NONE", "Maybe related to #200?"))).isEmpty();
    }

    @Test
    void prefersADuplicateOfCommentOverAnEarlierMaintainerReference() {
        assertThat(find(comment("MEMBER", "See also #200"), comment("NONE", "Duplicate of #100")))
                .contains(pair(100, DuplicateRule.DUPLICATE_OF));
    }

    @Test
    void skipsReferencesToUnknownOrNewerIssuesAndTakesTheNextOne() {
        // #300 isn't a stored issue (a pull request, or outside our window); #900 is newer than the duplicate.
        assertThat(find(comment("MEMBER", "Fixed by #300, see #900 and #100")))
                .contains(pair(100, DuplicateRule.MAINTAINER_REFERENCE));
    }

    @Test
    void ignoresAReferenceToTheDuplicateItself() {
        assertThat(find(comment("MEMBER", "Closing #500 in favour of #200")))
                .contains(pair(200, DuplicateRule.MAINTAINER_REFERENCE));
    }

    @Test
    void findsNothingWithoutComments() {
        assertThat(find()).isEmpty();
    }

    @Test
    void picksTheSameSpotCheckSampleForTheSameSeed() {
        List<DuplicatePair> pairs = IntStream.range(1, 41)
                .mapToObj(n -> new DuplicatePair(1000 + n, n, DuplicateRule.DUPLICATE_OF))
                .toList();

        List<DuplicatePair> sample = DuplicatePairs.sample(pairs, 30, 7);

        assertThat(sample).hasSize(30).isEqualTo(DuplicatePairs.sample(pairs, 30, 7));
        assertThat(sample).isSortedAccordingTo(Comparator.comparingInt(DuplicatePair::duplicate));
        assertThat(DuplicatePairs.sample(pairs.subList(0, 5), 30, 7)).hasSize(5); // fewer pairs than wanted: all
    }

    private static Optional<DuplicatePair> find(CommentText... comments) {
        return DuplicatePairs.find(DUPLICATE, DUPLICATE_CREATED, List.of(comments), KNOWN);
    }

    private static CommentText comment(String authorAssociation, String body) {
        return new CommentText(authorAssociation, body);
    }

    private static DuplicatePair pair(int original, DuplicateRule rule) {
        return new DuplicatePair(DUPLICATE, original, rule);
    }
}
