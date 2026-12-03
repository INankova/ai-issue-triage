package io.github.inankova.triage.llm;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * What every model call of one day (UTC) used, read from {@code llm_call} (ROADMAP P4.4).
 *
 * @param failed calls that ended with an error, such as a timeout
 * @param costUsd 0 for a local model
 */
public record DailyUsage(
        LocalDate day, long calls, long failed, long inputTokens, long outputTokens, BigDecimal costUsd) {}
