# Eval: B0-majority on classification-v1-dev

Started 2026-11-29T11:46:19Z · 200 issues

| Metric | Value |
|---|---:|
| **Macro-F1** | 0.067 |
| Accuracy | 20.0% (40 of 200) |
| Coverage at 95% precision | 0.0% (no threshold reaches 95%) |

## Per category

| Category | Expected | Predicted | Correct | Precision | Recall | F1 |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 40 | 0 | 0 | 0.000 | 0.000 | 0.000 |
| ENHANCEMENT | 40 | 0 | 0 | 0.000 | 0.000 | 0.000 |
| DOCUMENTATION | 40 | 0 | 0 | 0.000 | 0.000 | 0.000 |
| QUESTION | 40 | 0 | 0 | 0.000 | 0.000 | 0.000 |
| INVALID | 40 | 200 | 40 | 0.200 | 1.000 | 0.333 |

## Confusion matrix

Rows are the expected category, columns the predicted one.

| Expected \ Predicted | BUG | ENHANCEMENT | DOCUMENTATION | QUESTION | INVALID |
|---|---:|---:|---:|---:|---:|
| BUG | 0 | 0 | 0 | 0 | 40 |
| ENHANCEMENT | 0 | 0 | 0 | 0 | 40 |
| DOCUMENTATION | 0 | 0 | 0 | 0 | 40 |
| QUESTION | 0 | 0 | 0 | 0 | 40 |
| INVALID | 0 | 0 | 0 | 0 | 40 |

## Coverage curve

Each row accepts every prediction whose confidence is at or above the threshold.

| Threshold | Accepted | Coverage | Precision |
|---:|---:|---:|---:|
| 0.364 | 200 | 100.0% | 0.200 |
