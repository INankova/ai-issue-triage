# Eval: B1-keywords on classification-v1-dev

Started 2026-11-29T11:46:35Z · 200 issues

| Metric | Value |
|---|---:|
| **Macro-F1** | 0.358 |
| Accuracy | 39.0% (78 of 200) |
| Coverage at 95% precision | 0.0% (no threshold reaches 95%) |

## Per category

| Category | Expected | Predicted | Correct | Precision | Recall | F1 |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 40 | 47 | 15 | 0.319 | 0.375 | 0.345 |
| ENHANCEMENT | 40 | 9 | 7 | 0.778 | 0.175 | 0.286 |
| DOCUMENTATION | 40 | 50 | 35 | 0.700 | 0.875 | 0.778 |
| QUESTION | 40 | 4 | 2 | 0.500 | 0.050 | 0.091 |
| INVALID | 40 | 90 | 19 | 0.211 | 0.475 | 0.292 |

## Confusion matrix

Rows are the expected category, columns the predicted one.

| Expected \ Predicted | BUG | ENHANCEMENT | DOCUMENTATION | QUESTION | INVALID |
|---|---:|---:|---:|---:|---:|
| BUG | 15 | 1 | 5 | 0 | 19 |
| ENHANCEMENT | 4 | 7 | 3 | 1 | 25 |
| DOCUMENTATION | 0 | 1 | 35 | 0 | 4 |
| QUESTION | 14 | 0 | 1 | 2 | 23 |
| INVALID | 14 | 0 | 6 | 1 | 19 |

## Coverage curve

Each row accepts every prediction whose confidence is at or above the threshold.

| Threshold | Accepted | Coverage | Precision |
|---:|---:|---:|---:|
| 0.700 | 50 | 25.0% | 0.680 |
| 0.500 | 110 | 55.0% | 0.536 |
| 0.300 | 200 | 100.0% | 0.390 |
