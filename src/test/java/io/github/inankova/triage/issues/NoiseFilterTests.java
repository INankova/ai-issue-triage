package io.github.inankova.triage.issues;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Which issues are left out of every dataset (EVALUATION §2.1, ROADMAP P2.2). */
class NoiseFilterTests {

    @Test
    void keepsAnIssueFromAPersonWithOrdinaryLabels() {
        assertThat(NoiseFilter.exclusionOf(List.of("type: bug", "theme: aot"), false))
                .isEmpty();
    }

    @Test
    void keepsAnIssueWithoutLabels() {
        assertThat(NoiseFilter.exclusionOf(List.of(), false)).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "type: task",
                "type: dependency-upgrade",
                "type: epic",
                "status: forward-port",
                "status: back-port"
            })
    void excludesEachExcludedLabel(String label) {
        assertThat(NoiseFilter.exclusionOf(List.of(label), false)).contains(Exclusion.EXCLUDED_LABEL);
    }

    @Test
    void excludesAForwardPortEvenWhenItCarriesACategory() {
        // 2,567 such issues in the data (DATA §3): copies of a bug for another branch would be counted twice.
        assertThat(NoiseFilter.exclusionOf(List.of("type: bug", "status: forward-port"), false))
                .contains(Exclusion.EXCLUDED_LABEL);
    }

    @Test
    void excludesAnIssueOpenedByABot() {
        assertThat(NoiseFilter.exclusionOf(List.of("type: bug"), true)).contains(Exclusion.BOT_AUTHOR);
    }

    @Test
    void reportsTheBotWhenBothReasonsApply() {
        assertThat(NoiseFilter.exclusionOf(List.of("type: dependency-upgrade"), true))
                .contains(Exclusion.BOT_AUTHOR);
    }
}
