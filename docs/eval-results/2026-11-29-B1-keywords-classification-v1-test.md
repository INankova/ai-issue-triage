# Eval: B1-keywords on classification-v1-test

Started 2026-11-29T11:47:08Z · 300 issues

| Metric | Value |
|---|---:|
| **Macro-F1** | 0.302 |
| Accuracy | 30.7% (92 of 300) |
| Coverage at 95% precision | 0.0% (no threshold reaches 95%) |

## Per category

| Category | Expected | Predicted | Correct | Precision | Recall | F1 |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 80 | 56 | 14 | 0.250 | 0.175 | 0.206 |
| ENHANCEMENT | 70 | 15 | 10 | 0.667 | 0.143 | 0.235 |
| DOCUMENTATION | 50 | 74 | 39 | 0.527 | 0.780 | 0.629 |
| QUESTION | 50 | 8 | 6 | 0.750 | 0.120 | 0.207 |
| INVALID | 50 | 147 | 23 | 0.156 | 0.460 | 0.234 |

## Confusion matrix

Rows are the expected category, columns the predicted one.

| Expected \ Predicted | BUG | ENHANCEMENT | DOCUMENTATION | QUESTION | INVALID |
|---|---:|---:|---:|---:|---:|
| BUG | 14 | 4 | 13 | 0 | 49 |
| ENHANCEMENT | 5 | 10 | 4 | 1 | 50 |
| DOCUMENTATION | 1 | 0 | 39 | 0 | 10 |
| QUESTION | 21 | 1 | 7 | 6 | 15 |
| INVALID | 15 | 0 | 11 | 1 | 23 |

## Coverage curve

Each row accepts every prediction whose confidence is at or above the threshold.

| Threshold | Accepted | Coverage | Precision |
|---:|---:|---:|---:|
| 0.700 | 57 | 19.0% | 0.737 |
| 0.500 | 153 | 51.0% | 0.451 |
| 0.300 | 300 | 100.0% | 0.307 |
