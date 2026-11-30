package io.github.inankova.triage.llm;

import java.time.Instant;

/** Reads back what model calls used, from {@code llm_call} (EVALUATION §3.3). */
public interface LlmUsage {

    /** Sums up the calls for {@code purpose}, such as {@code triage}, that started from {@code from} up to {@code to}. */
    LlmUsageSummary summarize(String purpose, Instant from, Instant to);
}
