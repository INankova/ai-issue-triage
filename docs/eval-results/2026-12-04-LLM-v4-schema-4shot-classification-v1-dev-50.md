# Eval: LLM-v4-schema-4shot on classification-v1-dev-50

Started 2026-12-04T15:05:25Z · 50 issues

| Metric | Value |
|---|---:|
| **Macro-F1** | 0.505 |
| Accuracy | 54.0% (27 of 50) |
| Coverage at 95% precision | 2.0% (threshold 1.000) |
| Invalid output before / after the retry | 0.0% / 0.0% |
| Failed model calls | 0 of 50 |

## Per category

| Category | Expected | Predicted | Correct | Precision | Recall | F1 |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 10 | 22 | 7 | 0.318 | 0.700 | 0.438 |
| ENHANCEMENT | 10 | 9 | 8 | 0.889 | 0.800 | 0.842 |
| DOCUMENTATION | 10 | 9 | 9 | 1.000 | 0.900 | 0.947 |
| QUESTION | 10 | 10 | 3 | 0.300 | 0.300 | 0.300 |
| INVALID | 10 | 0 | 0 | 0.000 | 0.000 | 0.000 |

## Confusion matrix

Rows are the expected category, columns the predicted one.

| Expected \ Predicted | BUG | ENHANCEMENT | DOCUMENTATION | QUESTION | INVALID | No answer |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 7 | 1 | 0 | 2 | 0 | 0 |
| ENHANCEMENT | 1 | 8 | 0 | 1 | 0 | 0 |
| DOCUMENTATION | 0 | 0 | 9 | 1 | 0 | 0 |
| QUESTION | 7 | 0 | 0 | 3 | 0 | 0 |
| INVALID | 7 | 0 | 0 | 3 | 0 | 0 |

## Coverage curve

Each row accepts every prediction whose confidence is at or above the threshold.

| Threshold | Accepted | Coverage | Precision |
|---:|---:|---:|---:|
| 1.000 | 1 | 2.0% | 1.000 |
| 0.900 | 27 | 54.0% | 0.667 |
| 0.800 | 50 | 100.0% | 0.540 |

## Model calls

Measured from `llm_call`, retries included.

| Measure | Value |
|---|---:|
| Model | llama3.2 |
| Calls | 50 (0 failed) |
| Tokens in / out | 66,045 / 3,197 |
| Latency per call p50 / p95 | 16.3 s / 22.8 s |
| Cost | $0.0000 |
