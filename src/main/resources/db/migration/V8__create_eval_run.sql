-- The headline numbers of each eval run (DESIGN §7, EVALUATION §7, ROADMAP P4.4), for the metrics dashboard.
-- EvalCommand saves one row per run; the full report stays in eval-output/<run>/report.json.
CREATE TABLE eval_run (
    id             bigint           GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    dataset        text             NOT NULL,         -- classification-v1-test, ...
    classifier     text             NOT NULL,         -- B0-majority, B1-keywords, LLM-v1, ...
    model          text,                              -- NULL for a baseline, or a report from before P3.7
    issues         integer          NOT NULL CHECK (issues >= 0),
    macro_f1       double precision NOT NULL,
    accuracy       double precision NOT NULL,
    coverage_at_95 double precision NOT NULL,         -- share auto-acceptable at 95% precision (EVALUATION §3.1)
    invalid        integer          NOT NULL,         -- answers still invalid after the retry
    failed_calls   integer          NOT NULL,
    cost_usd       numeric(12,8),                     -- NULL for a baseline, which calls no model
    started_at     timestamptz      NOT NULL,
    -- One run is one classifier on one dataset at one moment, so importing a report twice stores it once.
    UNIQUE (dataset, classifier, started_at)
);
