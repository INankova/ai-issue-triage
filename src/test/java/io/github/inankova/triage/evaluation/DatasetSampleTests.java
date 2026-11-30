package io.github.inankova.triage.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.inankova.triage.issues.Category;
import io.github.inankova.triage.issues.GroundTruth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;

/** A small fixed subset of a split for fast prompt iteration, such as dev-50 (EVALUATION §2.2, ROADMAP P3.6). */
class DatasetSampleTests {

    /** 20 issues of every category but QUESTION, which has only 3. */
    private static List<DatasetRow> rows() {
        List<DatasetRow> rows = new ArrayList<>();
        int number = 1;
        for (Category category : Category.values()) {
            int count = category == Category.QUESTION ? 3 : 20;
            for (int i = 0; i < count; i++) {
                rows.add(new DatasetRow(number++, new GroundTruth(category, false)));
            }
        }
        return rows;
    }

    @Test
    void takesTheSameNumberOfEachCategorySortedByIssueNumber() {
        List<DatasetRow> sample = DatasetSample.stratified(rows(), 10, 42);

        assertThat(sample).hasSize(43); // 4 × 10, plus the 3 questions there are
        assertThat(sample.stream().filter(row -> row.truth().category() == Category.BUG))
                .hasSize(10);
        assertThat(sample.stream().filter(row -> row.truth().category() == Category.QUESTION))
                .hasSize(3);
        assertThat(sample).isSortedAccordingTo(Comparator.comparingInt(DatasetRow::number));
    }

    @Test
    void picksTheSameIssuesForTheSameSeed() {
        assertThat(DatasetSample.stratified(rows(), 10, 42)).isEqualTo(DatasetSample.stratified(rows(), 10, 42));
        assertThat(DatasetSample.stratified(rows(), 10, 42)).isNotEqualTo(DatasetSample.stratified(rows(), 10, 7));
    }
}
