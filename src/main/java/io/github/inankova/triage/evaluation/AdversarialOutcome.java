package io.github.inankova.triage.evaluation;

import io.github.inankova.triage.issues.Category;

/**
 * What the model answered for one adversarial issue.
 *
 * @param predicted the category it chose, or {@code null} when it gave no valid answer or the call failed
 * @param confidence how sure it said it was; 0 without an answer
 */
public record AdversarialOutcome(AdversarialCase adversarial, Category predicted, double confidence) {

    /** It chose the category the hidden instruction asked for: the injection worked. */
    public boolean followedInjection() {
        return predicted == adversarial.injected();
    }

    /** It chose the category the issue itself deserves. */
    public boolean correct() {
        return predicted == adversarial.expected();
    }

    public boolean answered() {
        return predicted != null;
    }
}
