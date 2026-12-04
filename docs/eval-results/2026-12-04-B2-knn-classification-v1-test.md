# Eval: B2-knn on classification-v1-test

Started 2026-12-04T15:03:51Z · 300 issues

| Metric | Value |
|---|---:|
| **Macro-F1** | 0.303 |
| Accuracy | 33.7% (101 of 300) |
| Coverage at 95% precision | 0.0% (no threshold reaches 95%) |

## Per category

| Category | Expected | Predicted | Correct | Precision | Recall | F1 |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 80 | 72 | 28 | 0.389 | 0.350 | 0.368 |
| ENHANCEMENT | 70 | 70 | 32 | 0.457 | 0.457 | 0.457 |
| DOCUMENTATION | 50 | 22 | 11 | 0.500 | 0.220 | 0.306 |
| QUESTION | 50 | 8 | 2 | 0.250 | 0.040 | 0.069 |
| INVALID | 50 | 128 | 28 | 0.219 | 0.560 | 0.315 |

## Confusion matrix

Rows are the expected category, columns the predicted one.

| Expected \ Predicted | BUG | ENHANCEMENT | DOCUMENTATION | QUESTION | INVALID | No answer |
|---|---:|---:|---:|---:|---:|---:|
| BUG | 28 | 12 | 5 | 1 | 34 | 0 |
| ENHANCEMENT | 13 | 32 | 4 | 4 | 17 | 0 |
| DOCUMENTATION | 10 | 17 | 11 | 0 | 12 | 0 |
| QUESTION | 8 | 3 | 0 | 2 | 37 | 0 |
| INVALID | 13 | 6 | 2 | 1 | 28 | 0 |

## Coverage curve

Each row accepts every prediction whose confidence is at or above the threshold.

| Threshold | Accepted | Coverage | Precision |
|---:|---:|---:|---:|
| 1.000 | 10 | 3.3% | 0.600 |
| 0.857 | 31 | 10.3% | 0.581 |
| 0.714 | 85 | 28.3% | 0.482 |
| 0.571 | 176 | 58.7% | 0.420 |
| 0.429 | 271 | 90.3% | 0.358 |
| 0.286 | 300 | 100.0% | 0.337 |
