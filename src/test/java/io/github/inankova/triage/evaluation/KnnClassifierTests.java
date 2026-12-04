package io.github.inankova.triage.evaluation;

import static io.github.inankova.triage.issues.Category.BUG;
import static io.github.inankova.triage.issues.Category.QUESTION;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.inankova.triage.evaluation.TrainPool.Example;
import io.github.inankova.triage.issues.Category;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** B2: the category most of the 7 most similar train-pool issues have (EVALUATION §4, ROADMAP P5.6). */
class KnnClassifierTests {

    @Test
    void isNamedB2() {
        assertThat(new KnnClassifier(pool(List.of())).name()).isEqualTo("B2-knn");
    }

    @Test
    void votesWithTheSevenNearestAndCountsTheShareAsConfidence() {
        // Nine examples: the seven nearest are 4 BUG and 3 QUESTION; two far ENHANCEMENT ones don't get a vote.
        List<Example> examples = new ArrayList<>();
        List<float[]> vectors = new ArrayList<>();
        add(examples, vectors, BUG, 4, new float[] {1, 0.1f});
        add(examples, vectors, QUESTION, 3, new float[] {1, 0.2f});
        add(examples, vectors, Category.ENHANCEMENT, 2, new float[] {0, 1});

        Prediction prediction = new KnnClassifier(pool(examples, vectors)).classify(new IssueText("New issue", ""));

        assertThat(prediction).isEqualTo(new Prediction(BUG, 4.0 / 7));
    }

    @Test
    void breaksATieWithTheMoreSimilarNeighbours() {
        // Fewer than seven examples: all of them vote, 2 against 2, and the QUESTION ones are closer.
        List<Example> examples = new ArrayList<>();
        List<float[]> vectors = new ArrayList<>();
        add(examples, vectors, BUG, 2, new float[] {1, 1});
        add(examples, vectors, QUESTION, 2, new float[] {1, 0.1f});

        assertThat(new KnnClassifier(pool(examples, vectors)).classify(new IssueText("New issue", "")))
                .isEqualTo(new Prediction(QUESTION, 0.5));
    }

    private static void add(List<Example> examples, List<float[]> vectors, Category category, int count, float[] v) {
        for (int i = 0; i < count; i++) {
            examples.add(new Example(examples.size() + 1, category, "Example " + (examples.size() + 1), ""));
            vectors.add(v);
        }
    }

    private static TrainPool pool(List<Example> examples) {
        return pool(examples, List.of());
    }

    /** A pool whose examples get these vectors in order, and whose query is (1, 0). */
    private static TrainPool pool(List<Example> examples, List<float[]> vectors) {
        return TrainPool.of(
                examples,
                texts -> texts.size() == 1 && texts.getFirst().startsWith("New issue")
                        ? List.of(new float[] {1, 0})
                        : vectors.subList(0, texts.size()),
                1_000);
    }
}
