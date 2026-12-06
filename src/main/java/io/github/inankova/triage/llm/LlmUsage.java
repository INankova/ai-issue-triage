package io.github.inankova.triage.llm;

import java.time.Instant;
import java.util.List;

/** Reads back what model calls used, from {@code llm_call} (EVALUATION §3.3). */
public interface LlmUsage {

    /** Sums up the calls for {@code purpose}, such as {@code triage}, that started from {@code from} up to {@code to}. */
    LlmUsageSummary summarize(String purpose, Instant from, Instant to);

    /**
     * Sums up every call per day (UTC) over {@code days} days up to the newest call's day, newest day first (P4.4). It
     * counts back from the newest call rather than from today, so a snapshot of old data still shows its days (P8.6). A
     * day without calls isn't listed.
     */
    List<DailyUsage> perDay(int days);
}
