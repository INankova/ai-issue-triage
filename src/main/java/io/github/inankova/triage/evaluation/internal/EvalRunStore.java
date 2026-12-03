package io.github.inankova.triage.evaluation.internal;

import io.github.inankova.triage.evaluation.EvalRun;
import io.github.inankova.triage.evaluation.EvalRuns;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Writes and reads {@code eval_run} (migration V8) with plain SQL. */
@Component
class EvalRunStore implements EvalRuns {

    private final JdbcClient jdbc;

    EvalRunStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Saves a run; returns {@code false} when it was stored already (same dataset, classifier and start). */
    boolean save(EvalRun run) {
        int inserted = jdbc.sql("""
                        INSERT INTO eval_run (dataset, classifier, model, issues, macro_f1, accuracy, coverage_at_95,
                                              invalid, failed_calls, cost_usd, started_at)
                        VALUES (:dataset, :classifier, :model, :issues, :macroF1, :accuracy, :coverageAt95,
                                :invalid, :failedCalls, :costUsd, :startedAt)
                        ON CONFLICT (dataset, classifier, started_at) DO NOTHING
                        """)
                .param("dataset", run.dataset())
                .param("classifier", run.classifier())
                .param("model", run.model())
                .param("issues", run.issues())
                .param("macroF1", run.macroF1())
                .param("accuracy", run.accuracy())
                .param("coverageAt95", run.coverageAt95())
                .param("invalid", run.invalid())
                .param("failedCalls", run.failedCalls())
                .param("costUsd", run.costUsd())
                .param("startedAt", run.startedAt().atOffset(ZoneOffset.UTC))
                .update();
        return inserted == 1;
    }

    @Override
    public List<EvalRun> latest() {
        // DISTINCT ON keeps the first row of each (dataset, classifier, model) group in the inner ORDER BY: the newest.
        // It treats NULL models as one group. The outer query then sorts the survivors for the page.
        return jdbc.sql("""
                        SELECT * FROM (
                            SELECT DISTINCT ON (dataset, classifier, model) *
                            FROM eval_run
                            ORDER BY dataset, classifier, model, started_at DESC
                        ) newest
                        ORDER BY CASE WHEN dataset LIKE '%-test%' THEN 0 ELSE 1 END, dataset, macro_f1 DESC
                        """)
                .query((rs, row) -> new EvalRun(
                        rs.getString("dataset"),
                        rs.getString("classifier"),
                        rs.getString("model"),
                        rs.getInt("issues"),
                        rs.getDouble("macro_f1"),
                        rs.getDouble("accuracy"),
                        rs.getDouble("coverage_at_95"),
                        rs.getInt("invalid"),
                        rs.getInt("failed_calls"),
                        rs.getBigDecimal("cost_usd"),
                        rs.getObject("started_at", OffsetDateTime.class).toInstant()))
                .list();
    }
}
