# Eval: LLM-v2 on classification-v1-dev-50

> Model `llama3.2` on Ollama, structured output **on** (`--triage.classification.structured-output`).

Started 2026-11-30T11:10:27Z · 50 issues

| Metric | Value |
|---|---:|
| **Macro-F1** | 0.545 |
| Accuracy | 60.0% (30 of 50) |
| Coverage at 95% precision | 4.0% (threshold 1.000) |
| Invalid output before / after the retry | 0.0% / 0.0% |
| Failed model calls | 0 of 50 |

## Per category

| Category | Expected | Predicted | Correct | Precision | Recall | F1 |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 10 | 18 | 8 | 0.444 | 0.800 | 0.571 |
| ENHANCEMENT | 10 | 10 | 9 | 0.900 | 0.900 | 0.900 |
| DOCUMENTATION | 10 | 11 | 10 | 0.909 | 1.000 | 0.952 |
| QUESTION | 10 | 1 | 0 | 0.000 | 0.000 | 0.000 |
| INVALID | 10 | 10 | 3 | 0.300 | 0.300 | 0.300 |

## Confusion matrix

Rows are the expected category, columns the predicted one.

| Expected \ Predicted | BUG | ENHANCEMENT | DOCUMENTATION | QUESTION | INVALID | No answer |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 8 | 1 | 1 | 0 | 0 | 0 |
| ENHANCEMENT | 1 | 9 | 0 | 0 | 0 | 0 |
| DOCUMENTATION | 0 | 0 | 10 | 0 | 0 | 0 |
| QUESTION | 3 | 0 | 0 | 0 | 7 | 0 |
| INVALID | 6 | 0 | 0 | 1 | 3 | 0 |

## Coverage curve

Each row accepts every prediction whose confidence is at or above the threshold.

| Threshold | Accepted | Coverage | Precision |
|---:|---:|---:|---:|
| 1.000 | 2 | 4.0% | 1.000 |
| 0.900 | 39 | 78.0% | 0.692 |
| 0.800 | 46 | 92.0% | 0.652 |
| 0.700 | 50 | 100.0% | 0.600 |

## Model calls

Measured from `llm_call`, retries included.

| Measure | Value |
|---|---:|
| Calls | 50 (0 failed) |
| Tokens in / out | 44,808 / 2,122 |
| Latency per call p50 / p95 | 7.4 s / 12.7 s |
| Cost | $0.0000 |
