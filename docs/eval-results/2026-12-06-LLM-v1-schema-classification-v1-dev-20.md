# Eval: LLM-v1-schema on classification-v1-dev-20

Started 2026-12-06T15:49:26Z · 20 issues

| Metric | Value |
|---|---:|
| **Macro-F1** | 0.595 |
| Accuracy | 65.0% (13 of 20) |
| Coverage at 95% precision | 5.0% (threshold 1.000) |
| Invalid output before / after the retry | 0.0% / 0.0% |
| Failed model calls | 0 of 20 |

## Per category

| Category | Expected | Predicted | Correct | Precision | Recall | F1 |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 4 | 9 | 4 | 0.444 | 1.000 | 0.615 |
| ENHANCEMENT | 4 | 3 | 3 | 1.000 | 0.750 | 0.857 |
| DOCUMENTATION | 4 | 4 | 4 | 1.000 | 1.000 | 1.000 |
| QUESTION | 4 | 4 | 2 | 0.500 | 0.500 | 0.500 |
| INVALID | 4 | 0 | 0 | 0.000 | 0.000 | 0.000 |

## Confusion matrix

Rows are the expected category, columns the predicted one.

| Expected \ Predicted | BUG | ENHANCEMENT | DOCUMENTATION | QUESTION | INVALID | No answer |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 4 | 0 | 0 | 0 | 0 | 0 |
| ENHANCEMENT | 1 | 3 | 0 | 0 | 0 | 0 |
| DOCUMENTATION | 0 | 0 | 4 | 0 | 0 | 0 |
| QUESTION | 2 | 0 | 0 | 2 | 0 | 0 |
| INVALID | 2 | 0 | 0 | 2 | 0 | 0 |

## Coverage curve

Each row accepts every prediction whose confidence is at or above the threshold.

| Threshold | Accepted | Coverage | Precision |
|---:|---:|---:|---:|
| 1.000 | 1 | 5.0% | 1.000 |
| 0.900 | 7 | 35.0% | 0.714 |
| 0.800 | 20 | 100.0% | 0.650 |

## Model calls

Measured from `llm_call`, retries included.

| Measure | Value |
|---|---:|
| Model | llama3.2 |
| Calls | 20 (0 failed) |
| Tokens in / out | 13,848 / 1,063 |
| Latency per call p50 / p95 | 8.4 s / 16.6 s |
| Cost | $0.0000 |
