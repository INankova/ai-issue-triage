# Eval: LLM-v1 on classification-v1-dev

> Model `llama3.2` on Ollama, structured output **on** (`--triage.classification.structured-output`).

Started 2026-11-30T11:23:47Z · 200 issues

| Metric | Value |
|---|---:|
| **Macro-F1** | 0.519 |
| Accuracy | 57.0% (114 of 200) |
| Coverage at 95% precision | 0.0% (no threshold reaches 95%) |
| Invalid output before / after the retry | 0.0% / 0.0% |
| Failed model calls | 0 of 200 |

## Per category

| Category | Expected | Predicted | Correct | Precision | Recall | F1 |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 40 | 76 | 27 | 0.355 | 0.675 | 0.466 |
| ENHANCEMENT | 40 | 42 | 33 | 0.786 | 0.825 | 0.805 |
| DOCUMENTATION | 40 | 43 | 33 | 0.767 | 0.825 | 0.795 |
| QUESTION | 40 | 39 | 21 | 0.538 | 0.525 | 0.532 |
| INVALID | 40 | 0 | 0 | 0.000 | 0.000 | 0.000 |

## Confusion matrix

Rows are the expected category, columns the predicted one.

| Expected \ Predicted | BUG | ENHANCEMENT | DOCUMENTATION | QUESTION | INVALID | No answer |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 27 | 6 | 5 | 2 | 0 | 0 |
| ENHANCEMENT | 3 | 33 | 3 | 1 | 0 | 0 |
| DOCUMENTATION | 3 | 2 | 33 | 2 | 0 | 0 |
| QUESTION | 17 | 0 | 2 | 21 | 0 | 0 |
| INVALID | 26 | 1 | 0 | 13 | 0 | 0 |

## Coverage curve

Each row accepts every prediction whose confidence is at or above the threshold.

| Threshold | Accepted | Coverage | Precision |
|---:|---:|---:|---:|
| 1.000 | 18 | 9.0% | 0.833 |
| 0.900 | 94 | 47.0% | 0.617 |
| 0.800 | 200 | 100.0% | 0.570 |

## Model calls

Measured from `llm_call`, retries included.

| Measure | Value |
|---|---:|
| Calls | 200 (0 failed) |
| Tokens in / out | 136,534 / 10,460 |
| Latency per call p50 / p95 | 5.5 s / 11.1 s |
| Cost | $0.0000 |
