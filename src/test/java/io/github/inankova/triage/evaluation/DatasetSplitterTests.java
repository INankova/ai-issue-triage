package io.github.inankova.triage.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.inankova.triage.issues.Category;
import io.github.inankova.triage.issues.GroundTruth;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** The time split and the stratified samples (EVALUATION §2.2, ROADMAP P2.3). */
class DatasetSplitterTests {

    private static final Instant DEV_START = Instant.parse("2024-01-01T00:00:00Z");

    private static final Instant TEST_START = Instant.parse("2025-01-01T00:00:00Z");

    @Test
    void putsEachIssueInTheSplitOfItsTimeWindow() {
        List<LabelledIssue> issues = List.of(
                issue(1, "2023-12-31T23:59:59Z", Category.BUG),
                issue(2, "2024-01-01T00:00:00Z", Category.BUG),
                issue(3, "2024-12-31T23:59:59Z", Category.BUG),
                issue(4, "2025-01-01T00:00:00Z", Category.BUG));

        DatasetSplit split = DatasetSplitter.split(issues, plan(1, 99, 99));

        assertThat(numbers(split.train())).containsExactly(1);
        assertThat(numbers(split.dev())).containsExactly(2, 3);
        assertThat(numbers(split.test())).containsExactly(4);
    }

    @Test
    void samplesDevAndTestToTheQuotaOfEachCategory() {
        List<LabelledIssue> issues = new ArrayList<>();
        issues.addAll(many(100, "2024-06-01T00:00:00Z", 10)); // 10 of each category in the dev window
        issues.addAll(many(500, "2025-06-01T00:00:00Z", 10)); // 10 of each category in the test window

        DatasetSplit split = DatasetSplitter.split(issues, plan(1, 2, 3));

        assertThat(countByCategory(split.dev())).isEqualTo(sameCountForEveryCategory(2));
        assertThat(countByCategory(split.test())).isEqualTo(sameCountForEveryCategory(3));
        assertThat(split.train()).isEmpty();
    }

    @Test
    void takesEveryIssueOfACategoryThatHasFewerThanItsQuota() {
        List<LabelledIssue> issues = List.of(
                issue(1, "2025-02-01T00:00:00Z", Category.QUESTION),
                issue(2, "2025-03-01T00:00:00Z", Category.QUESTION),
                issue(3, "2025-04-01T00:00:00Z", Category.BUG));

        DatasetSplit split = DatasetSplitter.split(issues, plan(1, 5, 5));

        assertThat(numbers(split.test())).containsExactly(1, 2, 3);
    }

    @Test
    void theSameSeedGivesTheSameSampleAndAnotherSeedADifferentOne() {
        List<LabelledIssue> issues = many(500, "2025-06-01T00:00:00Z", 20);

        DatasetSplit first = DatasetSplitter.split(issues, plan(7, 1, 5));
        DatasetSplit again = DatasetSplitter.split(issues, plan(7, 1, 5));
        DatasetSplit otherSeed = DatasetSplitter.split(issues, plan(8, 1, 5));

        assertThat(numbers(again.test())).isEqualTo(numbers(first.test()));
        assertThat(numbers(otherSeed.test())).isNotEqualTo(numbers(first.test()));
    }

    @Test
    void returnsEachSplitSortedByNumberSoFilesDiffCleanly() {
        List<LabelledIssue> issues = List.of(
                issue(30, "2023-01-03T00:00:00Z", Category.BUG), issue(10, "2023-01-01T00:00:00Z", Category.BUG));

        assertThat(numbers(DatasetSplitter.split(issues, plan(1, 1, 1)).train()))
                .containsExactly(10, 30);
    }

    private static SplitPlan plan(long seed, int devPerCategory, int testPerCategory) {
        return new SplitPlan("test", seed, DEV_START, TEST_START, quota(devPerCategory), quota(testPerCategory));
    }

    private static Map<Category, Integer> quota(int perCategory) {
        Map<Category, Integer> quota = new EnumMap<>(Category.class);
        for (Category category : Category.values()) {
            quota.put(category, perCategory);
        }
        return quota;
    }

    /** {@code perCategory} issues of every category, numbered from {@code firstNumber}, all created at {@code when}. */
    private static List<LabelledIssue> many(int firstNumber, String when, int perCategory) {
        List<LabelledIssue> issues = new ArrayList<>();
        int number = firstNumber;
        for (Category category : Category.values()) {
            for (int i = 0; i < perCategory; i++) {
                issues.add(issue(number++, when, category));
            }
        }
        return issues;
    }

    private static LabelledIssue issue(int number, String createdAt, Category category) {
        return new LabelledIssue(number, Instant.parse(createdAt), new GroundTruth(category, false));
    }

    private static List<Integer> numbers(List<LabelledIssue> issues) {
        return issues.stream().map(LabelledIssue::number).toList();
    }

    private static Map<Category, Long> countByCategory(List<LabelledIssue> issues) {
        return issues.stream()
                .collect(Collectors.groupingBy(issue -> issue.truth().category(), Collectors.counting()));
    }

    private static Map<Category, Long> sameCountForEveryCategory(long count) {
        return Arrays.stream(Category.values()).collect(Collectors.toMap(Function.identity(), category -> count));
    }
}
