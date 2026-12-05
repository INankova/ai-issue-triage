package io.github.inankova.triage.replies;

/** What a suggested reply does (DESIGN §10, ROADMAP P7.2). */
public enum ReplyKind {
    /** Answers the issue from the knowledge base, citing each source it uses. */
    ANSWER,
    /** The sources don't answer the issue, so the reply asks for what is missing to look into it. */
    NEEDS_INFO,
    /** The issue is a question: a fixed reply points to Stack Overflow, as the maintainers do. No model is asked. */
    STACK_OVERFLOW
}
