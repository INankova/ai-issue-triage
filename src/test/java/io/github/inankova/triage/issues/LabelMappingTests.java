package io.github.inankova.triage.issues;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Maintainers' labels → ground truth (DESIGN §8.1, ROADMAP P2.1). Each row is a label set, separated by ";", and the
 * category and regression flag it must map to.
 */
class LabelMappingTests {

    @ParameterizedTest(name = "[{0}] → {1}, regression={2}")
    @CsvSource(delimiter = '|', textBlock = """
            # One category label each
            type: bug                                      | BUG           | false
            type: regression                               | BUG           | true
            type: bug; type: regression                    | BUG           | true
            type: enhancement                              | ENHANCEMENT   | false
            type: documentation                            | DOCUMENTATION | false
            type: wiki-documentation                       | DOCUMENTATION | false
            for: stackoverflow                             | QUESTION      | false
            status: invalid                                | INVALID       | false

            # The conflicts found in the data (DATA §4): 322, 6 and 2 issues
            for: stackoverflow; status: invalid            | QUESTION      | false
            type: bug; status: invalid                     | INVALID       | false
            type: documentation; status: invalid           | INVALID       | false

            # The rest of the precedence: QUESTION > INVALID > DOCUMENTATION > BUG > ENHANCEMENT
            type: documentation; type: bug                 | DOCUMENTATION | false
            type: bug; type: enhancement                   | BUG           | false
            type: enhancement; for: stackoverflow          | QUESTION      | false

            # An invalid report isn't a regression, even if it was labelled one
            type: regression; status: invalid              | INVALID       | false

            # Labels that don't decide the category are ignored
            type: bug; status: superseded; theme: aot      | BUG           | false
            for: external-project; type: enhancement       | ENHANCEMENT   | false
            """)
    void mapsALabelSetToACategory(String labels, Category category, boolean regression) {
        assertThat(LabelMapping.groundTruthOf(split(labels))).contains(new GroundTruth(category, regression));
    }

    @ParameterizedTest(name = "[{0}] → no category")
    @ValueSource(
            strings = {
                "",
                "status: declined",
                "status: duplicate",
                "status: superseded; theme: aot",
                "for: external-project", // decided in P2.1: stays out, not INVALID
                "status: waiting-for-feedback" // needsInfo is postponed after v1 and maps to nothing
            })
    void leavesIssuesWithoutACategoryLabelOut(String labels) {
        assertThat(LabelMapping.groundTruthOf(split(labels))).isEmpty();
    }

    private static List<String> split(String labels) {
        return Arrays.stream(labels.split(";"))
                .map(String::strip)
                .filter(label -> !label.isEmpty())
                .toList();
    }
}
