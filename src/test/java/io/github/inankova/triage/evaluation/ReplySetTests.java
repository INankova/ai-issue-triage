package io.github.inankova.triage.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.inankova.triage.issues.Category;
import io.github.inankova.triage.issues.GroundTruth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** The issues the reply eval drafts for (EVALUATION §2.5, ROADMAP P7.4). */
class ReplySetTests {

    /** 10 dev issues of each category, numbered 1 to 50 in category order. */
    private static List<DatasetRow> dev() {
        List<DatasetRow> rows = new ArrayList<>();
        int number = 1;
        for (Category category : Category.values()) {
            for (int i = 0; i < 10; i++) {
                rows.add(new DatasetRow(number++, new GroundTruth(category, false)));
            }
        }
        return rows;
    }

    /** Every odd-numbered issue has a maintainer answer: 5 of each category. */
    private static final Set<Integer> ANSWERED =
            IntStream.rangeClosed(1, 50).filter(n -> n % 2 == 1).boxed().collect(Collectors.toSet());

    @Test
    void picksAnsweredIssuesOnlyTheSameNumberOfEachCategory() {
        List<DatasetRow> all =
                ReplySet.pick(dev(), IntStream.rangeClosed(1, 50).boxed().collect(Collectors.toSet()), 42);

        assertThat(all).hasSize(5 * ReplySet.PER_CATEGORY);
        assertThat(all.stream().filter(row -> row.truth().category() == Category.INVALID))
                .hasSize(ReplySet.PER_CATEGORY);
        assertThat(all).isSortedAccordingTo(Comparator.comparingInt(DatasetRow::number));

        // With only 5 answered issues per category, it takes those 5: a reply can only be judged against a real answer.
        List<DatasetRow> answered = ReplySet.pick(dev(), ANSWERED, 42);
        assertThat(answered).hasSize(25).allSatisfy(row -> assertThat(ANSWERED).contains(row.number()));
    }

    @Test
    void picksTheSameIssuesForTheSameSeed() {
        Set<Integer> all = IntStream.rangeClosed(1, 50).boxed().collect(Collectors.toSet());

        assertThat(ReplySet.pick(dev(), all, 42)).isEqualTo(ReplySet.pick(dev(), all, 42));
        assertThat(ReplySet.pick(dev(), all, 42)).isNotEqualTo(ReplySet.pick(dev(), all, 7));
    }
}
