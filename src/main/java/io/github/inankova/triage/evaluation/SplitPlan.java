package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.issues.Category;
import java.time.Instant;
import java.util.Map;

/**
 * How a dataset version is cut (EVALUATION §2.2). Issues created before {@code devStart} form the train pool, issues
 * from {@code devStart} to {@code testStart} are sampled for dev, and issues from {@code testStart} on for test.
 *
 * @param seed fixes the random samples, so the same data always gives the same files
 * @param devQuota how many issues of each category the dev set takes
 * @param testQuota how many issues of each category the test set takes
 */
public record SplitPlan(
        String version,
        long seed,
        Instant devStart,
        Instant testStart,
        Map<Category, Integer> devQuota,
        Map<Category, Integer> testQuota) {

    /**
     * Version 1 (ROADMAP P2.3). The test window starts in 2025 rather than at the newest 300 issues, because QUESTION
     * almost disappears after 2024 (DATA §7): from 2025 on there are enough questions for 50.
     */
    public static final SplitPlan V1 = new SplitPlan(
            "v1",
            20261129L,
            Instant.parse("2024-01-01T00:00:00Z"),
            Instant.parse("2025-01-01T00:00:00Z"),
            Map.of(
                    Category.BUG, 40,
                    Category.ENHANCEMENT, 40,
                    Category.DOCUMENTATION, 40,
                    Category.QUESTION, 40,
                    Category.INVALID, 40),
            Map.of(
                    Category.BUG, 80,
                    Category.ENHANCEMENT, 70,
                    Category.DOCUMENTATION, 50,
                    Category.QUESTION, 50,
                    Category.INVALID, 50));
}
