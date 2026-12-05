# Reply eval: judge–human agreement

eval-output\20261205-160507-replies-v1 · 22 replies scored by both the judge and a person

| Criterion | Agreement | Cohen's kappa | Passes (judge) | Passes (person) | Judge trusted (≥ 80%) |
|---|---:|---:|---:|---:|---|
| Grounded | 0.545 (12 of 22) | 0.197 | 9 | 19 | **no** |
| Correct | 0.682 (15 of 22) | -0.149 | 2 | 5 | **no** |
| Appropriate | 0.818 (18 of 22) | -0.073 | 1 | 3 | yes |

Below 80% agreement, only the person's scores count for that criterion (EVALUATION §3.4).

---

*Added when copied into the repository:*

- **Who the "person" is:** Claude Opus 5.5 scored the 22 replies from `review.md`, with a one-line reason each. The author checked every score and changed none.
- **Not blind:** Claude had seen the judge's scores earlier in the same session.
- **Appropriate:** its kappa is below 0, so its 82% agreement is chance. The hand scores count for all three criteria.
- **Rates with the hand scores, of 28 replies** (22 scored plus 6 invalid drafts, which fail all four):

  | Criterion | Rate |
  |---|---|
  | Grounded | 0.679 |
  | Cites | 0.786 |
  | Correct | 0.179 |
  | Appropriate | 0.107 |
  | All four | 0.071 (2 of 28) |

- See [EVALUATION §8](../EVALUATION.md#8-experiment-log).
