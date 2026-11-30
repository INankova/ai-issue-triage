package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.issues.Category;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * Picks a fixed subset of a split with the same number of issues per category, such as dev-50 (ROADMAP P3.6). A full
 * dev run with a local model takes half an hour; 50 issues take a few minutes, which is fast enough to compare prompts.
 *
 * <p>Like {@link DatasetSplitter}, it sorts by issue number before shuffling with a seeded {@link Random}, so the same
 * split and seed always give the same subset: every prompt version is measured on the same issues.
 */
public final class DatasetSample {

    private static final Comparator<DatasetRow> BY_NUMBER = Comparator.comparingInt(DatasetRow::number);

    private DatasetSample() {}

    /** {@code perCategory} issues of each category, or all of a smaller one, sorted by issue number. */
    public static List<DatasetRow> stratified(List<DatasetRow> rows, int perCategory, long seed) {
        List<DatasetRow> sample = new ArrayList<>();
        for (Category category : Category.values()) {
            List<DatasetRow> candidates = new ArrayList<>(rows.stream()
                    .filter(row -> row.truth().category() == category)
                    .sorted(BY_NUMBER)
                    .toList());
            Collections.shuffle(candidates, new Random(seed));
            sample.addAll(candidates.subList(0, Math.min(perCategory, candidates.size())));
        }
        sample.sort(BY_NUMBER);
        return List.copyOf(sample);
    }
}
