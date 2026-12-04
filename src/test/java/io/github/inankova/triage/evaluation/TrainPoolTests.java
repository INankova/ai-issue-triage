package io.github.inankova.triage.evaluation;

import static io.github.inankova.triage.issues.Category.BUG;
import static io.github.inankova.triage.issues.Category.DOCUMENTATION;
import static io.github.inankova.triage.issues.Category.QUESTION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import io.github.inankova.triage.evaluation.TrainPool.Example;
import io.github.inankova.triage.evaluation.TrainPool.Neighbour;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * The train pool's issues by embedding, for the kNN baseline and few-shot examples (ROADMAP P5.6). The stubbed embedder
 * maps each text's first line, the title, to a known two-number vector.
 */
class TrainPoolTests {

    private final Map<String, float[]> vectors = Map.of(
            "Close bug", new float[] {1, 0.1f},
            "Far question", new float[] {1, 1},
            "Unrelated docs", new float[] {0, 1},
            "New issue", new float[] {1, 0});

    /** Each batch of texts the stubbed embedder was asked for. */
    private final List<List<String>> calls = new ArrayList<>();

    private final TrainPool pool = TrainPool.of(
            List.of(
                    new Example(1, QUESTION, "Far question", "How do I?"),
                    new Example(2, BUG, "Close bug", "It breaks."),
                    new Example(3, DOCUMENTATION, "Unrelated docs", null)),
            this::embed,
            2);

    @Test
    void findsTheMostSimilarExamplesFirst() {
        List<Neighbour> nearest = pool.nearest(new IssueText("New issue", "Body"), 2);

        assertThat(nearest)
                .extracting(neighbour -> neighbour.example().number())
                .containsExactly(2, 1);
        assertThat(nearest.getFirst().similarity()).isCloseTo(0.995, within(0.001));
        assertThat(nearest.getFirst().example().category()).isEqualTo(BUG);
    }

    @Test
    void embedsThePoolOnceInBatchesAndEachQueryOnItsOwn() {
        pool.nearest(new IssueText("New issue", "Body"), 3);
        pool.nearest(new IssueText("New issue", "Body"), 3);

        // 3 examples, 2 per call, when the pool was built; then one call per query.
        assertThat(calls).extracting(List::size).containsExactly(2, 1, 1, 1);
        assertThat(pool.size()).isEqualTo(3);
    }

    private List<float[]> embed(List<String> texts) {
        calls.add(texts);
        return texts.stream()
                .map(text -> vectors.get(text.lines().findFirst().orElseThrow()))
                .toList();
    }
}
