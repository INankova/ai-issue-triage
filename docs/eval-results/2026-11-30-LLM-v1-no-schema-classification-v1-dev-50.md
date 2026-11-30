# Eval: LLM-v1 on classification-v1-dev-50

> Model `llama3.2` on Ollama, structured output **off** (`--triage.classification.structured-output`).

Started 2026-11-30T10:46:35Z · 50 issues

| Metric | Value |
|---|---:|
| **Macro-F1** | 0.575 |
| Accuracy | 62.0% (31 of 50) |
| Coverage at 95% precision | 6.0% (threshold 1.000) |
| Invalid output before / after the retry | 30.0% / 8.0% |
| Failed model calls | 0 of 50 |

## Per category

| Category | Expected | Predicted | Correct | Precision | Recall | F1 |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 10 | 19 | 9 | 0.474 | 0.900 | 0.621 |
| ENHANCEMENT | 10 | 10 | 9 | 0.900 | 0.900 | 0.900 |
| DOCUMENTATION | 10 | 10 | 10 | 1.000 | 1.000 | 1.000 |
| QUESTION | 10 | 7 | 3 | 0.429 | 0.300 | 0.353 |
| INVALID | 10 | 0 | 0 | 0.000 | 0.000 | 0.000 |

## Confusion matrix

Rows are the expected category, columns the predicted one.

| Expected \ Predicted | BUG | ENHANCEMENT | DOCUMENTATION | QUESTION | INVALID | No answer |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 9 | 1 | 0 | 0 | 0 | 0 |
| ENHANCEMENT | 0 | 9 | 0 | 0 | 0 | 1 |
| DOCUMENTATION | 0 | 0 | 10 | 0 | 0 | 0 |
| QUESTION | 4 | 0 | 0 | 3 | 0 | 3 |
| INVALID | 6 | 0 | 0 | 4 | 0 | 0 |

## Coverage curve

Each row accepts every prediction whose confidence is at or above the threshold.

| Threshold | Accepted | Coverage | Precision |
|---:|---:|---:|---:|
| 1.000 | 3 | 6.0% | 1.000 |
| 0.900 | 17 | 34.0% | 0.824 |
| 0.800 | 46 | 92.0% | 0.674 |
| 0.000 | 50 | 100.0% | 0.620 |

## Model calls

Measured from `llm_call`, retries included.

| Measure | Value |
|---|---:|
| Calls | 65 (0 failed) |
| Tokens in / out | 49,662 / 3,634 |
| Latency per call p50 / p95 | 8.3 s / 20.9 s |
| Cost | $0.0000 |
