package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.replies.KnowledgeSource;
import io.github.inankova.triage.replies.ReplyKind;
import java.util.List;

/**
 * What the reply judge sees of one drafted reply (ROADMAP P7.4). All the text is untrusted: the issue and the answers
 * come from GitHub, and the reply from a model.
 *
 * @param sources the answered issues the drafting model was shown, nearest first
 * @param realAnswer what the maintainers answered on the issue; the drafting model never saw it
 */
public record ReplyToJudge(
        int number,
        String title,
        String body,
        ReplyKind kind,
        String reply,
        List<KnowledgeSource> sources,
        String realAnswer) {}
