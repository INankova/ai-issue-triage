# Eval: LLM-v5-schema on classification-v1-dev-50

Started 2026-12-06T09:54:41Z · 50 issues

| Metric | Value |
|---|---:|
| **Macro-F1** | 0.524 |
| Accuracy | 58.0% (29 of 50) |
| Coverage at 95% precision | 14.0% (threshold 1.000) |
| Invalid output before / after the retry | 0.0% / 0.0% |
| Failed model calls | 0 of 50 |

## Per category

| Category | Expected | Predicted | Correct | Precision | Recall | F1 |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 10 | 24 | 8 | 0.333 | 0.800 | 0.471 |
| ENHANCEMENT | 10 | 10 | 9 | 0.900 | 0.900 | 0.900 |
| DOCUMENTATION | 10 | 10 | 10 | 1.000 | 1.000 | 1.000 |
| QUESTION | 10 | 6 | 2 | 0.333 | 0.200 | 0.250 |
| INVALID | 10 | 0 | 0 | 0.000 | 0.000 | 0.000 |

## Confusion matrix

Rows are the expected category, columns the predicted one.

| Expected \ Predicted | BUG | ENHANCEMENT | DOCUMENTATION | QUESTION | INVALID | No answer |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 8 | 1 | 0 | 1 | 0 | 0 |
| ENHANCEMENT | 1 | 9 | 0 | 0 | 0 | 0 |
| DOCUMENTATION | 0 | 0 | 10 | 0 | 0 | 0 |
| QUESTION | 8 | 0 | 0 | 2 | 0 | 0 |
| INVALID | 7 | 0 | 0 | 3 | 0 | 0 |

## Coverage curve

Each row accepts every prediction whose confidence is at or above the threshold.

| Threshold | Accepted | Coverage | Precision |
|---:|---:|---:|---:|
| 1.000 | 7 | 14.0% | 1.000 |
| 0.900 | 22 | 44.0% | 0.727 |
| 0.800 | 50 | 100.0% | 0.580 |

## Model calls

Measured from `llm_call`, retries included.

| Measure | Value |
|---|---:|
| Model | llama3.2 |
| Calls | 50 (0 failed) |
| Tokens in / out | 41,908 / 2,637 |
| Latency per call p50 / p95 | 9.6 s / 19.1 s |
| Cost | $0.0000 |
