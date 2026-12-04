# Duplicate judge eval: prompt v2, top 10 candidates

Started 2026-12-04T13:19:35Z · 20 known duplicates (pairs v1) · 20 dev issues without a known duplicate · first 50 of each
seeded list skipped · model llama3.2

| Metric | Value |
|---|---:|
| **Precision** of "duplicate" decisions | 0.235 (4 of 17) |
| **Recall** of duplicates | 0.200 (4 of 20) |
| Original among the candidates (ceiling for recall) | 0.700 (14 of 20) |
| Recall when the original was among the candidates | 0.286 |
| Issues without a known duplicate called a duplicate | 0.400 (8 of 20) |
| Precision expected at the real share of duplicates (3.6%) | 0.018 |
| Invalid output after the retry / answers that needed the retry / failed calls | 0 / 1 / 0 |

Model calls: 41, p50 latency 24.2 s, p95 39.3 s, cost $0.
