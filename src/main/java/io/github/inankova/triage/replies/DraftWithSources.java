package io.github.inankova.triage.replies;

import java.util.List;

/**
 * A drafted reply together with the sources the model was shown, answers included (ROADMAP P7.4). The draft itself
 * keeps only the sources' numbers; the reply eval's judge needs their text too.
 *
 * @param sources nearest first, the same issues as {@code draft.sources()}; empty for the Stack Overflow reply
 */
public record DraftWithSources(ReplyDraft draft, List<KnowledgeSource> sources) {}
