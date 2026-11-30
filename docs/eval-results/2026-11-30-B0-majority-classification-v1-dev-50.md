# Eval: B0-majority on classification-v1-dev-50

Started 2026-11-30T10:46:37Z · 50 issues

| Metric | Value |
|---|---:|
| **Macro-F1** | 0.067 |
| Accuracy | 20.0% (10 of 50) |
| Coverage at 95% precision | 0.0% (no threshold reaches 95%) |

## Per category

| Category | Expected | Predicted | Correct | Precision | Recall | F1 |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 10 | 0 | 0 | 0.000 | 0.000 | 0.000 |
| ENHANCEMENT | 10 | 0 | 0 | 0.000 | 0.000 | 0.000 |
| DOCUMENTATION | 10 | 0 | 0 | 0.000 | 0.000 | 0.000 |
| QUESTION | 10 | 0 | 0 | 0.000 | 0.000 | 0.000 |
| INVALID | 10 | 50 | 10 | 0.200 | 1.000 | 0.333 |

## Confusion matrix

Rows are the expected category, columns the predicted one.

| Expected \ Predicted | BUG | ENHANCEMENT | DOCUMENTATION | QUESTION | INVALID | No answer |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 0 | 0 | 0 | 0 | 10 | 0 |
| ENHANCEMENT | 0 | 0 | 0 | 0 | 10 | 0 |
| DOCUMENTATION | 0 | 0 | 0 | 0 | 10 | 0 |
| QUESTION | 0 | 0 | 0 | 0 | 10 | 0 |
| INVALID | 0 | 0 | 0 | 0 | 10 | 0 |

## Coverage curve

Each row accepts every prediction whose confidence is at or above the threshold.

| Threshold | Accepted | Coverage | Precision |
|---:|---:|---:|---:|
| 0.364 | 50 | 100.0% | 0.200 |
