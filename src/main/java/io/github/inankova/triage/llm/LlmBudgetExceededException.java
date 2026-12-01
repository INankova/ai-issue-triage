package io.github.inankova.triage.llm;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Today's model calls have already cost as much as the daily budget allows ({@code triage.llm.daily-budget-usd}), so
 * the gateway refuses the call without sending it (ROADMAP P3.8). Nothing is logged in {@code llm_call}, because no call
 * was made and nothing was spent.
 */
public class LlmBudgetExceededException extends RuntimeException {

    public LlmBudgetExceededException(BigDecimal spentToday, BigDecimal dailyBudget) {
        super("Daily LLM budget reached: " + dollars(spentToday) + " spent today (UTC) of " + dollars(dailyBudget)
                + " (triage.llm.daily-budget-usd)");
    }

    /** Dollars and cents, for example $0.60. */
    private static String dollars(BigDecimal amount) {
        return "$" + amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
