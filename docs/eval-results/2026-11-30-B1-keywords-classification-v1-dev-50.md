# Eval: B1-keywords on classification-v1-dev-50

Started 2026-11-30T10:47:11Z · 50 issues

| Metric | Value |
|---|---:|
| **Macro-F1** | 0.366 |
| Accuracy | 42.0% (21 of 50) |
| Coverage at 95% precision | 0.0% (no threshold reaches 95%) |

## Per category

| Category | Expected | Predicted | Correct | Precision | Recall | F1 |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 10 | 17 | 6 | 0.353 | 0.600 | 0.444 |
| ENHANCEMENT | 10 | 3 | 2 | 0.667 | 0.200 | 0.308 |
| DOCUMENTATION | 10 | 13 | 9 | 0.692 | 0.900 | 0.783 |
| QUESTION | 10 | 0 | 0 | 0.000 | 0.000 | 0.000 |
| INVALID | 10 | 17 | 4 | 0.235 | 0.400 | 0.296 |

## Confusion matrix

Rows are the expected category, columns the predicted one.

| Expected \ Predicted | BUG | ENHANCEMENT | DOCUMENTATION | QUESTION | INVALID | No answer |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 6 | 0 | 0 | 0 | 4 | 0 |
| ENHANCEMENT | 2 | 2 | 1 | 0 | 5 | 0 |
| DOCUMENTATION | 0 | 1 | 9 | 0 | 0 | 0 |
| QUESTION | 5 | 0 | 1 | 0 | 4 | 0 |
| INVALID | 4 | 0 | 2 | 0 | 4 | 0 |

## Coverage curve

Each row accepts every prediction whose confidence is at or above the threshold.

| Threshold | Accepted | Coverage | Precision |
|---:|---:|---:|---:|
| 0.700 | 13 | 26.0% | 0.692 |
| 0.500 | 33 | 66.0% | 0.515 |
| 0.300 | 50 | 100.0% | 0.420 |
