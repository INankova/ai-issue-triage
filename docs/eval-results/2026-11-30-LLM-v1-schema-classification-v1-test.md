# Eval: LLM-v1 on classification-v1-test

> Model `llama3.2` on Ollama, structured output **on** (`--triage.classification.structured-output`).

Started 2026-11-30T12:24:02Z · 300 issues

| Metric | Value |
|---|---:|
| **Macro-F1** | 0.502 |
| Accuracy | 56.3% (169 of 300) |
| Coverage at 95% precision | 0.0% (no threshold reaches 95%) |
| Invalid output before / after the retry | 0.0% / 0.0% |
| Failed model calls | 0 of 300 |

## Per category

| Category | Expected | Predicted | Correct | Precision | Recall | F1 |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 80 | 113 | 45 | 0.398 | 0.563 | 0.466 |
| ENHANCEMENT | 70 | 90 | 60 | 0.667 | 0.857 | 0.750 |
| DOCUMENTATION | 50 | 62 | 41 | 0.661 | 0.820 | 0.732 |
| QUESTION | 50 | 34 | 22 | 0.647 | 0.440 | 0.524 |
| INVALID | 50 | 1 | 1 | 1.000 | 0.020 | 0.039 |

## Confusion matrix

Rows are the expected category, columns the predicted one.

| Expected \ Predicted | BUG | ENHANCEMENT | DOCUMENTATION | QUESTION | INVALID | No answer |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 45 | 21 | 10 | 4 | 0 | 0 |
| ENHANCEMENT | 2 | 60 | 5 | 3 | 0 | 0 |
| DOCUMENTATION | 4 | 5 | 41 | 0 | 0 | 0 |
| QUESTION | 26 | 0 | 2 | 22 | 0 | 0 |
| INVALID | 36 | 4 | 4 | 5 | 1 | 0 |

## Coverage curve

Each row accepts every prediction whose confidence is at or above the threshold.

| Threshold | Accepted | Coverage | Precision |
|---:|---:|---:|---:|
| 1.000 | 31 | 10.3% | 0.774 |
| 0.900 | 139 | 46.3% | 0.647 |
| 0.800 | 300 | 100.0% | 0.563 |

## Model calls

Measured from `llm_call`, retries included.

| Measure | Value |
|---|---:|
| Calls | 300 (0 failed) |
| Tokens in / out | 200,465 / 15,556 |
| Latency per call p50 / p95 | 5.4 s / 12.5 s |
| Cost | $0.0000 |
