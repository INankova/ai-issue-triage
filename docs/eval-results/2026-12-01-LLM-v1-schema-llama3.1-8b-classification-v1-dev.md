# Eval: LLM-v1-schema on classification-v1-dev

> Model `llama3.1:8b` on Ollama, structured output **on**. The laptop slept overnight during the run; no call failed.

Started 2026-11-30T21:08:24Z · 200 issues

| Metric | Value |
|---|---:|
| **Macro-F1** | 0.455 |
| Accuracy | 51.5% (103 of 200) |
| Coverage at 95% precision | 0.0% (no threshold reaches 95%) |
| Invalid output before / after the retry | 0.0% / 0.0% |
| Failed model calls | 0 of 200 |

## Per category

| Category | Expected | Predicted | Correct | Precision | Recall | F1 |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 40 | 93 | 31 | 0.333 | 0.775 | 0.466 |
| ENHANCEMENT | 40 | 67 | 38 | 0.567 | 0.950 | 0.710 |
| DOCUMENTATION | 40 | 27 | 25 | 0.926 | 0.625 | 0.746 |
| QUESTION | 40 | 11 | 9 | 0.818 | 0.225 | 0.353 |
| INVALID | 40 | 2 | 0 | 0.000 | 0.000 | 0.000 |

## Confusion matrix

Rows are the expected category, columns the predicted one.

| Expected \ Predicted | BUG | ENHANCEMENT | DOCUMENTATION | QUESTION | INVALID | No answer |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 31 | 7 | 2 | 0 | 0 | 0 |
| ENHANCEMENT | 2 | 38 | 0 | 0 | 0 | 0 |
| DOCUMENTATION | 3 | 12 | 25 | 0 | 0 | 0 |
| QUESTION | 24 | 5 | 0 | 9 | 2 | 0 |
| INVALID | 33 | 5 | 0 | 2 | 0 | 0 |

## Coverage curve

Each row accepts every prediction whose confidence is at or above the threshold.

| Threshold | Accepted | Coverage | Precision |
|---:|---:|---:|---:|
| 1.000 | 132 | 66.0% | 0.667 |
| 0.900 | 182 | 91.0% | 0.566 |
| 0.800 | 200 | 100.0% | 0.515 |

## Model calls

Measured from `llm_call`, retries included.

| Measure | Value |
|---|---:|
| Model | llama3.1:8b |
| Calls | 200 (0 failed) |
| Tokens in / out | 134,534 / 10,727 |
| Latency per call p50 / p95 | 14.7 s / 31.7 s |
| Cost | $0.0000 |
