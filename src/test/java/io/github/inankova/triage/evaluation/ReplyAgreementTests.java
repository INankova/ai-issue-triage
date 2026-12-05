package io.github.inankova.triage.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * How well the LLM judge agrees with a person on the same replies (EVALUATION §3.4, ROADMAP P7.4). Below 80% agreement
 * on a criterion, only the human scores count for it.
 */
class ReplyAgreementTests {

    private static final Map<Integer, ReplyScores> JUDGE = Map.of(
            1, new ReplyScores(true, true, true),
            2, new ReplyScores(true, false, true),
            3, new ReplyScores(false, false, true),
            4, new ReplyScores(true, true, true),
            5, new ReplyScores(true, true, true),
            6, new ReplyScores(false, false, false)); // not scored by hand

    private static final Map<Integer, ReplyScores> HUMAN = Map.of(
            1, new ReplyScores(true, true, true),
            2, new ReplyScores(true, true, true),
            3, new ReplyScores(false, false, true),
            4, new ReplyScores(false, true, true),
            5, new ReplyScores(true, false, true),
            7, new ReplyScores(true, true, true)); // not scored by the judge

    @Test
    void comparesOnlyTheRepliesBothScored() {
        assertThat(ReplyAgreement.of(JUDGE, HUMAN).compared()).isEqualTo(5);
    }

    @Test
    void measuresThePercentAgreementPerCriterion() {
        ReplyAgreement agreement = ReplyAgreement.of(JUDGE, HUMAN);

        assertThat(agreement.grounded().agreed()).isEqualTo(4); // all but #4
        assertThat(agreement.grounded().rate()).isCloseTo(0.8, within(0.001));
        assertThat(agreement.correct().agreed()).isEqualTo(3); // all but #2 and #5
        assertThat(agreement.correct().rate()).isCloseTo(0.6, within(0.001));
        assertThat(agreement.appropriate().rate()).isEqualTo(1.0);
    }

    @Test
    void trustsTheJudgeOnACriterionOnlyFrom80Percent() {
        ReplyAgreement agreement = ReplyAgreement.of(JUDGE, HUMAN);

        assertThat(agreement.grounded().judgeTrusted()).isTrue();
        assertThat(agreement.correct().judgeTrusted()).isFalse();
        assertThat(agreement.appropriate().judgeTrusted()).isTrue();
    }

    @Test
    void kappaCorrectsTheAgreementForChance() {
        ReplyAgreement agreement = ReplyAgreement.of(JUDGE, HUMAN);

        // grounded: the judge says true 4 times of 5, the person 3 times, so chance alone agrees 0.8 × 0.6 + 0.2 × 0.4
        // = 0.56 of the time, and kappa = (0.8 - 0.56) / (1 - 0.56).
        assertThat(agreement.grounded().kappa()).isCloseTo(0.24 / 0.44, within(0.001));
        // correct: both say true 3 times of 5: chance = 0.6 × 0.6 + 0.4 × 0.4 = 0.52.
        assertThat(agreement.correct().kappa()).isCloseTo(0.08 / 0.48, within(0.001));
        // appropriate: both always say true, so chance explains everything and kappa is undefined.
        assertThat(agreement.appropriate().kappa()).isNaN();
    }

    @Test
    void trustsNothingWithNothingToCompare() {
        ReplyAgreement agreement = ReplyAgreement.of(JUDGE, Map.of());

        assertThat(agreement.compared()).isZero();
        assertThat(agreement.grounded().judgeTrusted()).isFalse();
    }
}
