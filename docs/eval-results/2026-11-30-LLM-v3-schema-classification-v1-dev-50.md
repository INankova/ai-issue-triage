# Eval: LLM-v3 on classification-v1-dev-50

> Model `llama3.2` on Ollama, structured output **on** (`--triage.classification.structured-output`).

Started 2026-11-30T11:17:50Z · 50 issues

| Metric | Value |
|---|---:|
| **Macro-F1** | 0.607 |
| Accuracy | 64.0% (32 of 50) |
| Coverage at 95% precision | 0.0% (no threshold reaches 95%) |
| Invalid output before / after the retry | 0.0% / 0.0% |
| Failed model calls | 0 of 50 |

## Per category

| Category | Expected | Predicted | Correct | Precision | Recall | F1 |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 10 | 22 | 8 | 0.364 | 0.800 | 0.500 |
| ENHANCEMENT | 10 | 10 | 9 | 0.900 | 0.900 | 0.900 |
| DOCUMENTATION | 10 | 11 | 10 | 0.909 | 1.000 | 0.952 |
| QUESTION | 10 | 6 | 4 | 0.667 | 0.400 | 0.500 |
| INVALID | 10 | 1 | 1 | 1.000 | 0.100 | 0.182 |

## Confusion matrix

Rows are the expected category, columns the predicted one.

| Expected \ Predicted | BUG | ENHANCEMENT | DOCUMENTATION | QUESTION | INVALID | No answer |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 8 | 1 | 1 | 0 | 0 | 0 |
| ENHANCEMENT | 1 | 9 | 0 | 0 | 0 | 0 |
| DOCUMENTATION | 0 | 0 | 10 | 0 | 0 | 0 |
| QUESTION | 6 | 0 | 0 | 4 | 0 | 0 |
| INVALID | 7 | 0 | 0 | 2 | 1 | 0 |

## Coverage curve

Each row accepts every prediction whose confidence is at or above the threshold.

| Threshold | Accepted | Coverage | Precision |
|---:|---:|---:|---:|
| 0.900 | 5 | 10.0% | 0.800 |
| 0.800 | 50 | 100.0% | 0.640 |

## Model calls

Measured from `llm_call`, retries included.

| Measure | Value |
|---|---:|
| Calls | 50 (0 failed) |
| Tokens in / out | 39,308 / 2,059 |
| Latency per call p50 / p95 | 6.0 s / 10.4 s |
| Cost | $0.0000 |
