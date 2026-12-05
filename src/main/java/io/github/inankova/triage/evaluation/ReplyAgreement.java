package io.github.inankova.triage.evaluation;

import java.util.Map;
import java.util.function.Predicate;

/**
 * How well the LLM judge agrees with a person who scored the same replies (EVALUATION §3.4, ROADMAP P7.4). Only replies
 * that both scored are compared.
 *
 * @param compared how many replies both scored
 */
public record ReplyAgreement(int compared, Criterion grounded, Criterion correct, Criterion appropriate) {

    /** From this share of agreement on, the judge's scores for a criterion are trusted; below it, only the person's. */
    public static final double TRUSTED = 0.8;

    /**
     * The agreement on one criterion.
     *
     * @param agreed replies the judge and the person scored the same
     * @param kappa Cohen's kappa: the agreement beyond what chance would give, from 1 (perfect) through 0 (no better
     *     than chance). It is {@code NaN} when chance explains everything, for example when both always say "true".
     *     Percent agreement alone looks good when nearly every reply passes; kappa shows that.
     */
    public record Criterion(int agreed, int compared, double kappa) {

        public double rate() {
            return Ratio.of(agreed, compared);
        }

        public boolean judgeTrusted() {
            return compared > 0 && rate() >= TRUSTED;
        }
    }

    public static ReplyAgreement of(Map<Integer, ReplyScores> judge, Map<Integer, ReplyScores> human) {
        Criterion grounded = criterion(judge, human, ReplyScores::grounded);
        return new ReplyAgreement(
                grounded.compared(), // the same replies for every criterion
                grounded,
                criterion(judge, human, ReplyScores::correct),
                criterion(judge, human, ReplyScores::appropriate));
    }

    private static Criterion criterion(
            Map<Integer, ReplyScores> judge, Map<Integer, ReplyScores> human, Predicate<ReplyScores> passes) {
        int compared = 0;
        int agreed = 0;
        int judgeTrue = 0;
        int humanTrue = 0;
        for (Map.Entry<Integer, ReplyScores> entry : judge.entrySet()) {
            ReplyScores person = human.get(entry.getKey());
            if (person == null) {
                continue;
            }
            boolean byJudge = passes.test(entry.getValue());
            boolean byPerson = passes.test(person);
            compared++;
            agreed += byJudge == byPerson ? 1 : 0;
            judgeTrue += byJudge ? 1 : 0;
            humanTrue += byPerson ? 1 : 0;
        }
        return new Criterion(agreed, compared, kappa(agreed, judgeTrue, humanTrue, compared));
    }

    /**
     * (observed − chance) / (1 − chance), where chance is how often two raters with these shares of "true" would agree
     * by luck: both true plus both false.
     */
    private static double kappa(int agreed, int judgeTrue, int humanTrue, int compared) {
        if (compared == 0) {
            return Double.NaN;
        }
        double observed = (double) agreed / compared;
        double judgeShare = (double) judgeTrue / compared;
        double humanShare = (double) humanTrue / compared;
        double chance = judgeShare * humanShare + (1 - judgeShare) * (1 - humanShare);
        return chance == 1 ? Double.NaN : (observed - chance) / (1 - chance);
    }
}
