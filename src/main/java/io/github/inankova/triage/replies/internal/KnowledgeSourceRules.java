package io.github.inankova.triage.replies.internal;

import io.github.inankova.triage.issues.Issue;
import java.util.List;
import java.util.Set;

/**
 * Which closed issues are worth a request for their comments (ROADMAP P7.1). The ones left out would add no answer
 * worth citing:
 *
 * <ul>
 *   <li>automation: dependency upgrades, and the forward and back ports of a fix to other branches;
 *   <li>pointers to another issue: duplicates and issues superseded by a pull request, whose answer is on the other
 *       issue;
 *   <li>issues opened by a bot.
 * </ul>
 */
final class KnowledgeSourceRules {

    static final Set<String> LEFT_OUT_LABELS = Set.of(
            "type: dependency-upgrade",
            "status: forward-port",
            "status: back-port",
            "status: duplicate",
            "status: superseded");

    private KnowledgeSourceRules() {}

    static boolean isCandidate(Issue issue) {
        return isCandidate(issue.getLabels(), issue.getStateReason(), issue.isAuthorBot());
    }

    static boolean isCandidate(List<String> labels, String stateReason, boolean authorIsBot) {
        return !authorIsBot
                && !"duplicate".equals(stateReason)
                && labels.stream().noneMatch(LEFT_OUT_LABELS::contains);
    }
}
