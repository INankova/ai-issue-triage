package io.github.inankova.triage.evaluation;

/**
 * The scores a judge or a person gives one drafted reply, each pass or fail (EVALUATION §3.4, ROADMAP P7.4). The fourth
 * criterion, Cites, is checked in code, so nobody scores it.
 *
 * @param grounded everything the reply states comes from the issue or the sources it was shown
 * @param correct nothing in it contradicts what the maintainers really answered
 * @param appropriate polite, and the right kind of reply: an answer, a request for missing information, or a pointer to
 *     Stack Overflow
 */
public record ReplyScores(boolean grounded, boolean correct, boolean appropriate) {}
