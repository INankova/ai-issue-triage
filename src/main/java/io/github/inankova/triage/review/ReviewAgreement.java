package io.github.inankova.triage.review;

/**
 * How often reviewers agreed with the model, over every stored decision (ROADMAP P4.4). It measures the model on the
 * issues people actually reviewed, next to the eval numbers measured on a frozen dataset.
 *
 * @param accepted decisions that kept the model's category
 * @param corrected decisions that replaced it
 */
public record ReviewAgreement(long accepted, long corrected) {

    public long reviewed() {
        return accepted + corrected;
    }

    /** The share of decisions that accepted the model's category, or {@code null} before the first review. */
    public Double rate() {
        return reviewed() == 0 ? null : (double) accepted / reviewed();
    }
}
