package io.github.inankova.triage.evaluation;

/** A share of a whole that is 0 instead of NaN when the whole is 0, the usual convention for precision and recall. */
final class Ratio {

    private Ratio() {}

    static double of(int part, int whole) {
        return whole == 0 ? 0 : (double) part / whole;
    }
}
