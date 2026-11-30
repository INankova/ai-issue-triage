# Eval: LLM-v1 on classification-v1-dev-50

> Model `llama3.2` on Ollama, structured output **on** (`--triage.classification.structured-output`).

Started 2026-11-30T11:05:07Z · 50 issues

| Metric | Value |
|---|---:|
| **Macro-F1** | 0.620 |
| Accuracy | 68.0% (34 of 50) |
| Coverage at 95% precision | 2.0% (threshold 1.000) |
| Invalid output before / after the retry | 0.0% / 0.0% |
| Failed model calls | 0 of 50 |

## Per category

| Category | Expected | Predicted | Correct | Precision | Recall | F1 |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 10 | 20 | 9 | 0.450 | 0.900 | 0.600 |
| ENHANCEMENT | 10 | 10 | 9 | 0.900 | 0.900 | 0.900 |
| DOCUMENTATION | 10 | 10 | 10 | 1.000 | 1.000 | 1.000 |
| QUESTION | 10 | 10 | 6 | 0.600 | 0.600 | 0.600 |
| INVALID | 10 | 0 | 0 | 0.000 | 0.000 | 0.000 |

## Confusion matrix

Rows are the expected category, columns the predicted one.

| Expected \ Predicted | BUG | ENHANCEMENT | DOCUMENTATION | QUESTION | INVALID | No answer |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 9 | 1 | 0 | 0 | 0 | 0 |
| ENHANCEMENT | 1 | 9 | 0 | 0 | 0 | 0 |
| DOCUMENTATION | 0 | 0 | 10 | 0 | 0 | 0 |
| QUESTION | 4 | 0 | 0 | 6 | 0 | 0 |
| INVALID | 6 | 0 | 0 | 4 | 0 | 0 |

## Coverage curve

Each row accepts every prediction whose confidence is at or above the threshold.

| Threshold | Accepted | Coverage | Precision |
|---:|---:|---:|---:|
| 1.000 | 1 | 2.0% | 1.000 |
| 0.900 | 22 | 44.0% | 0.727 |
| 0.800 | 50 | 100.0% | 0.680 |

## Model calls

Measured from `llm_call`, retries included.

| Measure | Value |
|---|---:|
| Calls | 50 (0 failed) |
| Tokens in / out | 35,858 / 2,652 |
| Latency per call p50 / p95 | 5.5 s / 9.0 s |
| Cost | $0.0000 |
