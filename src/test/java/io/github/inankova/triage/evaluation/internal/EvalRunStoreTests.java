package io.github.inankova.triage.evaluation.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.inankova.triage.TestcontainersConfiguration;
import io.github.inankova.triage.evaluation.EvalRun;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Storing eval runs in {@code eval_run} (migration V8) and reading the latest ones for the dashboard (P4.4). */
@DataJpaTest
@Import(TestcontainersConfiguration.class)
class EvalRunStoreTests {

    private final EvalRunStore store;

    EvalRunStoreTests(@Autowired JdbcClient jdbc) {
        this.store = new EvalRunStore(jdbc);
    }

    @Test
    void savesEveryField() {
        EvalRun run = llmRun("classification-v1-test", "llama3.2", 0.502, "2026-11-30T12:24:02Z");

        assertThat(store.save(run)).isTrue();

        assertThat(store.latest()).containsExactly(run);
    }

    @Test
    void storesARunOnceWhenItIsSavedTwice() {
        // Importing the same report folder again must not count a run twice.
        EvalRun run = baseline("classification-v1-dev", "B1-keywords", 0.30, "2026-11-29T11:45:36Z");

        assertThat(store.save(run)).isTrue();
        assertThat(store.save(run)).isFalse();

        assertThat(store.latest()).hasSize(1);
    }

    @Test
    void keepsTheNewestRunOfEachClassifierAndModelPerDatasetTestSplitFirst() {
        store.save(baseline("classification-v1-dev", "B1-keywords", 0.30, "2026-11-29T11:45:36Z"));
        store.save(llmRun("classification-v1-dev", "llama3.2", 0.47, "2026-11-30T11:00:00Z"));
        store.save(llmRun("classification-v1-dev", "llama3.2", 0.52, "2026-11-30T12:00:00Z")); // newer: replaces 0.47
        store.save(llmRun("classification-v1-dev", "llama3.1:8b", 0.46, "2026-12-01T09:00:00Z")); // another model
        store.save(llmRun("classification-v1-dev", null, 0.58, "2026-11-30T10:00:00Z")); // model not recorded
        store.save(baseline("classification-v1-test", "B1-keywords", 0.30, "2026-11-29T11:47:08Z"));
        store.save(llmRun("classification-v1-test", "llama3.2", 0.50, "2026-11-30T12:24:02Z"));

        // The test split comes first because it is the number that counts (EVALUATION §6); then best macro-F1 first.
        assertThat(store.latest())
                .extracting(EvalRun::dataset, EvalRun::classifier, EvalRun::model, EvalRun::macroF1)
                .containsExactly(
                        tuple("classification-v1-test", "LLM-v1", "llama3.2", 0.50),
                        tuple("classification-v1-test", "B1-keywords", null, 0.30),
                        tuple("classification-v1-dev", "LLM-v1", null, 0.58),
                        tuple("classification-v1-dev", "LLM-v1", "llama3.2", 0.52),
                        tuple("classification-v1-dev", "LLM-v1", "llama3.1:8b", 0.46),
                        tuple("classification-v1-dev", "B1-keywords", null, 0.30));
    }

    @Test
    void findsNothingBeforeTheFirstRun() {
        assertThat(store.latest()).isEmpty();
    }

    private static EvalRun llmRun(String dataset, String model, double macroF1, String startedAt) {
        return new EvalRun(
                dataset,
                "LLM-v1",
                model,
                300,
                macroF1,
                0.563,
                0.0,
                1,
                2,
                new BigDecimal("0.01250000"), // eight decimals, like llm_call.cost_usd, so equals() holds
                Instant.parse(startedAt));
    }

    private static EvalRun baseline(String dataset, String classifier, double macroF1, String startedAt) {
        return new EvalRun(dataset, classifier, null, 300, macroF1, 0.4, 0.0, 0, 0, null, Instant.parse(startedAt));
    }
}
