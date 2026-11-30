# Eval: LLM-v1 on classification-v1-test

> Model `llama3.2` on Ollama, structured output **off** (`--triage.classification.structured-output`).

Started 2026-11-30T11:44:41Z · 300 issues

| Metric | Value |
|---|---:|
| **Macro-F1** | 0.472 |
| Accuracy | 52.7% (158 of 300) |
| Coverage at 95% precision | 0.0% (no threshold reaches 95%) |
| Invalid output before / after the retry | 24.0% / 4.0% |
| Failed model calls | 0 of 300 |

## Per category

| Category | Expected | Predicted | Correct | Precision | Recall | F1 |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 80 | 101 | 40 | 0.396 | 0.500 | 0.442 |
| ENHANCEMENT | 70 | 95 | 60 | 0.632 | 0.857 | 0.727 |
| DOCUMENTATION | 50 | 62 | 39 | 0.629 | 0.780 | 0.696 |
| QUESTION | 50 | 29 | 18 | 0.621 | 0.360 | 0.456 |
| INVALID | 50 | 1 | 1 | 1.000 | 0.020 | 0.039 |

## Confusion matrix

Rows are the expected category, columns the predicted one.

| Expected \ Predicted | BUG | ENHANCEMENT | DOCUMENTATION | QUESTION | INVALID | No answer |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 40 | 24 | 10 | 4 | 0 | 2 |
| ENHANCEMENT | 2 | 60 | 6 | 2 | 0 | 0 |
| DOCUMENTATION | 4 | 6 | 39 | 1 | 0 | 0 |
| QUESTION | 24 | 1 | 2 | 18 | 0 | 5 |
| INVALID | 31 | 4 | 5 | 4 | 1 | 5 |

## Coverage curve

Each row accepts every prediction whose confidence is at or above the threshold.

| Threshold | Accepted | Coverage | Precision |
|---:|---:|---:|---:|
| 1.000 | 33 | 11.0% | 0.788 |
| 0.900 | 136 | 45.3% | 0.610 |
| 0.800 | 288 | 96.0% | 0.549 |
| 0.000 | 300 | 100.0% | 0.527 |

## Model calls

Measured from `llm_call`, retries included.

| Measure | Value |
|---|---:|
| Calls | 372 (0 failed) |
| Tokens in / out | 271,248 / 20,718 |
| Latency per call p50 / p95 | 5.4 s / 12.5 s |
| Cost | $0.0000 |
