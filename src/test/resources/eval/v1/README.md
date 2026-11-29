# Dataset v1

Frozen evaluation data for AI Issue Triage (EVALUATION §2). Each CSV row holds GitHub issue numbers of spring-projects/spring-boot with their expected labels; issue text is never stored here. Made by the `datasets` command (ROADMAP P2.3, P2.4); don't edit these files by hand.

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

## Duplicate pairs

`duplicates.csv` holds 273 pairs of a duplicate and its original (EVALUATION §2.3). Both are stored issues that pass the noise filter, and the original is older. 183 were found by a "duplicate of #N" comment or an issue link (`DUPLICATE_OF`), 90 by a maintainer's "#N" reference (`MAINTAINER_REFERENCE`).

### Spot-check sample

These 30 pairs, picked with the same seed, are checked by hand (ROADMAP P2.4). The result is recorded in EVALUATION §2.3.

| Duplicate | Original | Rule |
|---|---|---|
| [#30148](https://github.com/spring-projects/spring-boot/issues/30148) | [#30026](https://github.com/spring-projects/spring-boot/issues/30026) | DUPLICATE_OF |
| [#32183](https://github.com/spring-projects/spring-boot/issues/32183) | [#32126](https://github.com/spring-projects/spring-boot/issues/32126) | DUPLICATE_OF |
| [#33299](https://github.com/spring-projects/spring-boot/issues/33299) | [#33278](https://github.com/spring-projects/spring-boot/issues/33278) | MAINTAINER_REFERENCE |
| [#34028](https://github.com/spring-projects/spring-boot/issues/34028) | [#33633](https://github.com/spring-projects/spring-boot/issues/33633) | DUPLICATE_OF |
| [#36652](https://github.com/spring-projects/spring-boot/issues/36652) | [#36592](https://github.com/spring-projects/spring-boot/issues/36592) | DUPLICATE_OF |
| [#37041](https://github.com/spring-projects/spring-boot/issues/37041) | [#31138](https://github.com/spring-projects/spring-boot/issues/31138) | DUPLICATE_OF |
| [#37186](https://github.com/spring-projects/spring-boot/issues/37186) | [#34232](https://github.com/spring-projects/spring-boot/issues/34232) | DUPLICATE_OF |
| [#37639](https://github.com/spring-projects/spring-boot/issues/37639) | [#37634](https://github.com/spring-projects/spring-boot/issues/37634) | DUPLICATE_OF |
| [#38503](https://github.com/spring-projects/spring-boot/issues/38503) | [#33344](https://github.com/spring-projects/spring-boot/issues/33344) | MAINTAINER_REFERENCE |
| [#38552](https://github.com/spring-projects/spring-boot/issues/38552) | [#38536](https://github.com/spring-projects/spring-boot/issues/38536) | DUPLICATE_OF |
| [#38616](https://github.com/spring-projects/spring-boot/issues/38616) | [#38572](https://github.com/spring-projects/spring-boot/issues/38572) | DUPLICATE_OF |
| [#39351](https://github.com/spring-projects/spring-boot/issues/39351) | [#38936](https://github.com/spring-projects/spring-boot/issues/38936) | DUPLICATE_OF |
| [#40084](https://github.com/spring-projects/spring-boot/issues/40084) | [#40060](https://github.com/spring-projects/spring-boot/issues/40060) | DUPLICATE_OF |
| [#40089](https://github.com/spring-projects/spring-boot/issues/40089) | [#40060](https://github.com/spring-projects/spring-boot/issues/40060) | DUPLICATE_OF |
| [#40183](https://github.com/spring-projects/spring-boot/issues/40183) | [#37568](https://github.com/spring-projects/spring-boot/issues/37568) | DUPLICATE_OF |
| [#40579](https://github.com/spring-projects/spring-boot/issues/40579) | [#40578](https://github.com/spring-projects/spring-boot/issues/40578) | DUPLICATE_OF |
| [#41151](https://github.com/spring-projects/spring-boot/issues/41151) | [#36266](https://github.com/spring-projects/spring-boot/issues/36266) | DUPLICATE_OF |
| [#41288](https://github.com/spring-projects/spring-boot/issues/41288) | [#41287](https://github.com/spring-projects/spring-boot/issues/41287) | MAINTAINER_REFERENCE |
| [#41545](https://github.com/spring-projects/spring-boot/issues/41545) | [#38199](https://github.com/spring-projects/spring-boot/issues/38199) | DUPLICATE_OF |
| [#42039](https://github.com/spring-projects/spring-boot/issues/42039) | [#42031](https://github.com/spring-projects/spring-boot/issues/42031) | MAINTAINER_REFERENCE |
| [#42607](https://github.com/spring-projects/spring-boot/issues/42607) | [#41996](https://github.com/spring-projects/spring-boot/issues/41996) | DUPLICATE_OF |
| [#42963](https://github.com/spring-projects/spring-boot/issues/42963) | [#31337](https://github.com/spring-projects/spring-boot/issues/31337) | DUPLICATE_OF |
| [#47293](https://github.com/spring-projects/spring-boot/issues/47293) | [#47272](https://github.com/spring-projects/spring-boot/issues/47272) | MAINTAINER_REFERENCE |
| [#47624](https://github.com/spring-projects/spring-boot/issues/47624) | [#47485](https://github.com/spring-projects/spring-boot/issues/47485) | DUPLICATE_OF |
| [#48285](https://github.com/spring-projects/spring-boot/issues/48285) | [#48033](https://github.com/spring-projects/spring-boot/issues/48033) | MAINTAINER_REFERENCE |
| [#48411](https://github.com/spring-projects/spring-boot/issues/48411) | [#40268](https://github.com/spring-projects/spring-boot/issues/40268) | DUPLICATE_OF |
| [#49539](https://github.com/spring-projects/spring-boot/issues/49539) | [#32466](https://github.com/spring-projects/spring-boot/issues/32466) | DUPLICATE_OF |
| [#50904](https://github.com/spring-projects/spring-boot/issues/50904) | [#50902](https://github.com/spring-projects/spring-boot/issues/50902) | DUPLICATE_OF |
| [#50912](https://github.com/spring-projects/spring-boot/issues/50912) | [#50778](https://github.com/spring-projects/spring-boot/issues/50778) | DUPLICATE_OF |
| [#51395](https://github.com/spring-projects/spring-boot/issues/51395) | [#51363](https://github.com/spring-projects/spring-boot/issues/51363) | DUPLICATE_OF |
