package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.issues.Category;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Splits labelled issues by time into train, dev and test (EVALUATION §2.2, ROADMAP P2.3).
 *
 * <p>Splitting by creation time keeps the evaluation honest: the model is tuned on older issues and tested on newer
 * ones, as it would be in real use, and no test issue can leak into few-shot examples drawn from the train pool.
 *
 * <p>Dev and test are <em>stratified</em>: each takes a fixed number of issues per category, picked at random. The
 * randomness is reproducible. Candidates are first sorted by number, so the database's row order can't matter, and
 * then shuffled with a {@link Random} seeded from the plan. Java specifies {@code Random}'s algorithm, so the same seed
 * gives the same shuffle on every machine.
 */
public final class DatasetSplitter {

    private static final Comparator<LabelledIssue> BY_NUMBER = Comparator.comparingInt(LabelledIssue::number);

    private DatasetSplitter() {}

    public static DatasetSplit split(List<LabelledIssue> issues, SplitPlan plan) {
        List<LabelledIssue> train = new ArrayList<>();
        List<LabelledIssue> devWindow = new ArrayList<>();
        List<LabelledIssue> testWindow = new ArrayList<>();
        for (LabelledIssue issue : issues) {
            Instant created = issue.createdAt();
            if (created.isBefore(plan.devStart())) {
                train.add(issue);
            } else if (created.isBefore(plan.testStart())) {
                devWindow.add(issue);
            } else {
                testWindow.add(issue);
            }
        }
        return new DatasetSplit(
                sorted(train),
                sorted(sample(devWindow, plan.devQuota(), plan.seed())),
                sorted(sample(testWindow, plan.testQuota(), plan.seed())));
    }

    /** For each category, its quota of issues picked at random from the window; all of them if there are fewer. */
    private static List<LabelledIssue> sample(List<LabelledIssue> window, Map<Category, Integer> quota, long seed) {
        List<LabelledIssue> sample = new ArrayList<>();
        for (Category category : Category.values()) {
            List<LabelledIssue> candidates = new ArrayList<>(window.stream()
                    .filter(issue -> issue.truth().category() == category)
                    .sorted(BY_NUMBER)
                    .toList());
            Collections.shuffle(candidates, new Random(seed));
            int wanted = quota.getOrDefault(category, 0);
            sample.addAll(candidates.subList(0, Math.min(wanted, candidates.size())));
        }
        return sample;
    }

    private static List<LabelledIssue> sorted(List<LabelledIssue> issues) {
        return issues.stream().sorted(BY_NUMBER).toList();
    }
}
