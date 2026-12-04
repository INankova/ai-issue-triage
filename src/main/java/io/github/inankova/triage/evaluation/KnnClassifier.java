package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.evaluation.TrainPool.Neighbour;
import io.github.inankova.triage.issues.Category;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * B2 (EVALUATION §4, ROADMAP P5.6): the category most of the {@value #K} most similar train-pool issues have. No model
 * is asked; it only needs the embeddings. A tie goes to the category whose neighbours are more similar in total.
 */
public final class KnnClassifier implements Classifier {

    /** How many neighbours vote (EVALUATION §4). */
    public static final int K = 7;

    private final TrainPool pool;

    public KnnClassifier(TrainPool pool) {
        this.pool = pool;
    }

    @Override
    public String name() {
        return "B2-knn";
    }

    /** The winning category, with the share of the votes it got as confidence: 5 of 7 neighbours is 0.71. */
    @Override
    public Prediction classify(IssueText issue) {
        List<Neighbour> neighbours = pool.nearest(issue, K);
        Map<Category, Integer> votes = new EnumMap<>(Category.class);
        Map<Category, Double> similarity = new EnumMap<>(Category.class);
        for (Neighbour neighbour : neighbours) {
            Category category = neighbour.example().category();
            votes.merge(category, 1, Integer::sum);
            similarity.merge(category, neighbour.similarity(), Double::sum);
        }
        Category winner = votes.keySet().stream()
                .max(Comparator.comparing((Category category) -> votes.get(category))
                        .thenComparing(similarity::get))
                .orElseThrow(() -> new IllegalStateException("The train pool is empty"));
        return new Prediction(winner, (double) votes.get(winner) / neighbours.size());
    }
}
