# Eval: B0-majority on classification-v1-test

Started 2026-11-29T11:46:52Z · 300 issues

| Metric | Value |
|---|---:|
| **Macro-F1** | 0.057 |
| Accuracy | 16.7% (50 of 300) |
| Coverage at 95% precision | 0.0% (no threshold reaches 95%) |

## Per category

| Category | Expected | Predicted | Correct | Precision | Recall | F1 |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 80 | 0 | 0 | 0.000 | 0.000 | 0.000 |
| ENHANCEMENT | 70 | 0 | 0 | 0.000 | 0.000 | 0.000 |
| DOCUMENTATION | 50 | 0 | 0 | 0.000 | 0.000 | 0.000 |
| QUESTION | 50 | 0 | 0 | 0.000 | 0.000 | 0.000 |
| INVALID | 50 | 300 | 50 | 0.167 | 1.000 | 0.286 |

## Confusion matrix

Rows are the expected category, columns the predicted one.

| Expected \ Predicted | BUG | ENHANCEMENT | DOCUMENTATION | QUESTION | INVALID |
|---|---:|---:|---:|---:|---:|
| BUG | 0 | 0 | 0 | 0 | 80 |
| ENHANCEMENT | 0 | 0 | 0 | 0 | 70 |
| DOCUMENTATION | 0 | 0 | 0 | 0 | 50 |
| QUESTION | 0 | 0 | 0 | 0 | 50 |
| INVALID | 0 | 0 | 0 | 0 | 50 |

## Coverage curve

Each row accepts every prediction whose confidence is at or above the threshold.

| Threshold | Accepted | Coverage | Precision |
|---:|---:|---:|---:|
| 0.364 | 300 | 100.0% | 0.167 |
