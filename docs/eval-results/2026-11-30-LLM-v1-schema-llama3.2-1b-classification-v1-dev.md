# Eval: LLM-v1-schema on classification-v1-dev

> Model `llama3.2:1b` on Ollama, structured output **on**. The laptop slept during the run, which explains the 15 timed-out calls and the long p95.

Started 2026-11-30T18:24:13Z · 200 issues

| Metric | Value |
|---|---:|
| **Macro-F1** | 0.113 |
| Accuracy | 21.0% (42 of 200) |
| Coverage at 95% precision | 0.0% (no threshold reaches 95%) |
| Invalid output before / after the retry | 2.0% / 0.0% |
| Failed model calls | 15 of 200 |

## Per category

| Category | Expected | Predicted | Correct | Precision | Recall | F1 |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 40 | 172 | 37 | 0.215 | 0.925 | 0.349 |
| ENHANCEMENT | 40 | 0 | 0 | 0.000 | 0.000 | 0.000 |
| DOCUMENTATION | 40 | 2 | 2 | 1.000 | 0.050 | 0.095 |
| QUESTION | 40 | 9 | 3 | 0.333 | 0.075 | 0.122 |
| INVALID | 40 | 2 | 0 | 0.000 | 0.000 | 0.000 |

## Confusion matrix

Rows are the expected category, columns the predicted one.

| Expected \ Predicted | BUG | ENHANCEMENT | DOCUMENTATION | QUESTION | INVALID | No answer |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 37 | 0 | 0 | 0 | 1 | 2 |
| ENHANCEMENT | 35 | 0 | 0 | 1 | 1 | 3 |
| DOCUMENTATION | 33 | 0 | 2 | 3 | 0 | 2 |
| QUESTION | 34 | 0 | 0 | 3 | 0 | 3 |
| INVALID | 33 | 0 | 0 | 2 | 0 | 5 |

## Coverage curve

Each row accepts every prediction whose confidence is at or above the threshold.

| Threshold | Accepted | Coverage | Precision |
|---:|---:|---:|---:|
| 0.900 | 10 | 5.0% | 0.200 |
| 0.800 | 163 | 81.5% | 0.239 |
| 0.700 | 166 | 83.0% | 0.235 |
| 0.600 | 170 | 85.0% | 0.229 |
| 0.500 | 171 | 85.5% | 0.228 |
| 0.300 | 183 | 91.5% | 0.224 |
| 0.200 | 185 | 92.5% | 0.227 |
| 0.000 | 200 | 100.0% | 0.210 |

## Model calls

Measured from `llm_call`, retries included.

| Measure | Value |
|---|---:|
| Model | llama3.2:1b |
| Calls | 204 (15 failed) |
| Tokens in / out | 130,230 / 15,755 |
| Latency per call p50 / p95 | 6.0 s / 362.0 s |
| Cost | $0.0000 |
