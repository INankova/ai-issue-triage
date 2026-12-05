# Reply eval: reply prompt v1, judge prompt v1

Started 2026-12-05T16:05:07Z · 30 dev issues with a maintainer answer (`replies.csv`) · sources closed before each issue was opened · drafts by llama3.2 · judge llama3.1:8b

| Criterion | Passes | Rate |
|---|---:|---:|
| Grounded | 9 of 28 | 0.321 |
| Cites (checked in code) | 22 of 28 | 0.786 |
| Correct | 2 of 28 | 0.071 |
| Appropriate | 1 of 28 | 0.036 |
| **All four** | 1 of 28 | **0.036** |

Invalid drafts after the retry: 6 (they fail every criterion) · drafts that needed the retry: 18 · unscored (a failed call or an invalid judge answer): 2

| Kind (scored replies) | Replies | Grounded | Correct | Appropriate | All four |
|---|---:|---:|---:|---:|---:|
| ANSWER | 3 | 0 | 0 | 0 | 0 |
| NEEDS_INFO | 17 | 9 | 2 | 1 | 1 |
| STACK_OVERFLOW | 2 | 0 | 0 | 0 | 0 |

Drafting calls: 46, p50 latency 21.2 s, p95 34.3 s. Judge calls: 24, p50 latency 63.1 s, p95 179.9 s. Cost $0.

The judge's scores are trusted for a criterion only if they agree with a person's on at least 80% of the replies (`--replies.agreement`, EVALUATION §3.4).
