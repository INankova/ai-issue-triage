package io.github.inankova.triage.replies.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Which closed issues are worth asking GitHub for their comments (ROADMAP P7.1). */
class KnowledgeSourceRulesTests {

    @Test
    void aClosedIssueAboutAProblemIsACandidate() {
        assertThat(KnowledgeSourceRules.isCandidate(List.of("type: bug", "for: stackoverflow"), "completed", false))
                .isTrue();
        assertThat(KnowledgeSourceRules.isCandidate(List.of(), "not_planned", false))
                .isTrue();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "type: dependency-upgrade",
                "status: forward-port",
                "status: back-port",
                "status: duplicate",
                "status: superseded"
            })
    void automationAndPointersToOtherIssuesAreLeftOut(String label) {
        assertThat(KnowledgeSourceRules.isCandidate(List.of("type: task", label), "completed", false))
                .isFalse();
    }

    @Test
    void anIssueClosedAsADuplicateIsLeftOut() {
        // The original holds the answer; the duplicate only points to it.
        assertThat(KnowledgeSourceRules.isCandidate(List.of(), "duplicate", false))
                .isFalse();
    }

    @Test
    void anIssueOpenedByABotIsLeftOut() {
        assertThat(KnowledgeSourceRules.isCandidate(List.of(), "completed", true))
                .isFalse();
    }
}
