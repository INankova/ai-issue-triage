package io.github.inankova.triage.review;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** How often reviewers agreed with the model (P4.4). */
class ReviewAgreementTests {

    @Test
    void isTheShareOfDecisionsThatAcceptedTheModelsCategory() {
        ReviewAgreement agreement = new ReviewAgreement(3, 1);

        assertThat(agreement.reviewed()).isEqualTo(4);
        assertThat(agreement.rate()).isEqualTo(0.75);
    }

    @Test
    void hasNoRateBeforeTheFirstReview() {
        // 0% would claim that reviewers always disagreed; there is simply nothing to measure yet.
        assertThat(new ReviewAgreement(0, 0).rate()).isNull();
    }
}
