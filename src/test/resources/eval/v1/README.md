# Dataset v1

Frozen evaluation data for AI Issue Triage (EVALUATION §2). Each CSV row is a GitHub issue number of spring-projects/spring-boot with its expected labels; issue text is never stored here. Made by the `datasets` command (ROADMAP P2.3); don't edit these files by hand.

- Source: 20000 issues of spring-projects/spring-boot (#29433 to #52983): 13147 excluded by the noise filter, 2148 without a category, 4705 usable
- Seed: `20261129`
- Train: every usable issue created before 2024-01-01
- Dev: issues created from 2024-01-01 to before 2025-01-01, sampled per category: BUG 40, ENHANCEMENT 40, DOCUMENTATION 40, QUESTION 40, INVALID 40
- Test: issues created from 2025-01-01 on, sampled per category: BUG 80, ENHANCEMENT 70, DOCUMENTATION 50, QUESTION 50, INVALID 50

| Split | Issues | BUG | ENHANCEMENT | DOCUMENTATION | QUESTION | INVALID |
|---|---:|---:|---:|---:|---:|---:|
| train | 2264 | 466 | 480 | 234 | 259 | 825 |
| dev | 200 | 40 | 40 | 40 | 40 | 40 |
| test | 300 | 80 | 70 | 50 | 50 | 50 |
