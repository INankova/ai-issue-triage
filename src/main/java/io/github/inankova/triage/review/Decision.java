package io.github.inankova.triage.review;

/** What a reviewer did with a classification (ROADMAP P4.2). */
public enum Decision {
    /** The model's category is right. */
    ACCEPT,
    /** The model's category is wrong, and the reviewer gave the right one. */
    CORRECT
}
