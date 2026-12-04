# Eval: B2-knn on classification-v1-dev

Started 2026-12-04T15:02:46Z · 200 issues

| Metric | Value |
|---|---:|
| **Macro-F1** | 0.432 |
| Accuracy | 46.5% (93 of 200) |
| Coverage at 95% precision | 0.5% (threshold 1.000) |

## Per category

| Category | Expected | Predicted | Correct | Precision | Recall | F1 |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 40 | 46 | 20 | 0.435 | 0.500 | 0.465 |
| ENHANCEMENT | 40 | 38 | 24 | 0.632 | 0.600 | 0.615 |
| DOCUMENTATION | 40 | 19 | 16 | 0.842 | 0.400 | 0.542 |
| QUESTION | 40 | 8 | 1 | 0.125 | 0.025 | 0.042 |
| INVALID | 40 | 89 | 32 | 0.360 | 0.800 | 0.496 |

## Confusion matrix

Rows are the expected category, columns the predicted one.

| Expected \ Predicted | BUG | ENHANCEMENT | DOCUMENTATION | QUESTION | INVALID | No answer |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 20 | 4 | 1 | 2 | 13 | 0 |
| ENHANCEMENT | 6 | 24 | 1 | 1 | 8 | 0 |
| DOCUMENTATION | 6 | 5 | 16 | 1 | 12 | 0 |
| QUESTION | 11 | 4 | 0 | 1 | 24 | 0 |
| INVALID | 3 | 1 | 1 | 3 | 32 | 0 |

## Coverage curve

Each row accepts every prediction whose confidence is at or above the threshold.

| Threshold | Accepted | Coverage | Precision |
|---:|---:|---:|---:|
| 1.000 | 1 | 0.5% | 1.000 |
| 0.857 | 12 | 6.0% | 0.583 |
| 0.714 | 48 | 24.0% | 0.563 |
| 0.571 | 119 | 59.5% | 0.487 |
| 0.429 | 187 | 93.5% | 0.471 |
| 0.286 | 200 | 100.0% | 0.465 |
