package io.github.inankova.triage.replies;

/**
 * Drafts a suggested reply to a stored issue (DESIGN §10, ROADMAP P7.2):
 *
 * <ul>
 *   <li>an issue classified as a {@code QUESTION} gets the fixed Stack Overflow reply;
 *   <li>any other issue goes to the language model with the nearest answered issues from the {@link KnowledgeBase}. It
 *       answers from them, citing each one it uses, or asks for what is missing.
 * </ul>
 */
public interface ReplyDrafter {

    /**
     * Drafts a reply without storing it; the reply eval (P7.4) uses this.
     *
     * @throws IllegalArgumentException if the issue isn't stored
     * @throws io.github.inankova.triage.llm.LlmException if the model can't be reached
     */
    ReplyDraft draft(String repo, int number);

    /** {@link #draft}, then stores the draft in {@code reply_draft}, valid or not. */
    ReplyDraft draftAndSave(String repo, int number);
}
