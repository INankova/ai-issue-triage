# Data report

What the imported issues look like, measured before any evaluation dataset is built (ROADMAP P1.7). The findings decide the label mapping (P2.1), the dataset splits (P2.3) and the duplicate pairs (P2.4).

| | |
|---|---|
| **Snapshot** | Import run #3, 2026-11-29 |
| **Data** | The 20,000 most recently created issues of [spring-projects/spring-boot](https://github.com/spring-projects/spring-boot): #29433–#52983, created 2022-01-16 to 2026-11-28 |
| **Not imported** | 3,077 pull requests (23,077 entries seen) |
| **Comments** | 1,636 comments on the 722 issues marked as duplicates (P1.6) |
| **Reproduce** | Import with `--limit=20000` ([OPERATIONS](OPERATIONS.md#commands)), then run the queries below against the local database (`docker exec -it ai-issue-triage-postgres-1 psql -U triage -d triage`). Numbers move a little whenever the import runs again. |

This report holds counts only, no issue text ([CLAUDE.md](../CLAUDE.md)).

*History:* the first version (2026-11-28) measured only the 5,000 newest issues. That window was too short: 28 questions, 20 duplicate pairs and a train pool of 398 issues. Its main recommendation was this longer import.

## Key findings

1. **About a quarter of the issues are usable for classification.** 4,705 of 20,000 have no excluded label and a category. Three labels exclude most issues: `type: dependency-upgrade` (30%), `status: forward-port` (24%) and `type: task` (22%).
2. **The classes are imbalanced.** INVALID 1,594 (34%) · ENHANCEMENT 1,104 (23%) · BUG 985 (21%) · DOCUMENTATION 563 (12%) · QUESTION 459 (10%). Accuracy alone would flatter a model that favours INVALID, so macro-F1 stays the main metric (EVALUATION §3.1).
3. **QUESTION almost disappears after 2024.** Maintainers labelled 115–144 issues a year `for: stackoverflow` from 2022 to 2024, then 53 in 2025 and 7 in 2026. The newest 300 usable issues hold only 5 questions. A test set built purely from the newest issues can't measure QUESTION. This is a shift over time, not a lack of data, and P2.3 has to design around it.
4. **The `needsInfo` proxy has no data.** `status: waiting-for-feedback` (DESIGN §8.1) appears on **0** of 20,000 issues, because maintainers remove it once feedback arrives. Only the label history (timeline events) still shows it.
5. **There are enough duplicate pairs.** 722 issues are marked as duplicates. Comment rule 1 ("duplicate of #N" or an issue link) gives **207 valid pairs** from 204 duplicates: the original is in the database and older. That is above the 100 EVALUATION §2.3 asks for, before rule 2 or timeline cross-references.
6. **No issue has a bot author.** Team members open the dependency-upgrade issues, so the exclusion has to work through labels.
7. **Category conflicts follow one pattern.** 330 kept issues have two categories. 322 of them are QUESTION + INVALID, most likely questions redirected to Stack Overflow and also marked invalid. The rest are 6 BUG + INVALID and 2 DOCUMENTATION + INVALID. The precedence rule QUESTION > INVALID > DOCUMENTATION > BUG > ENHANCEMENT settles all of them. Without it, most questions would be lost.
8. **Long bodies need truncating.** Usable bodies have a median of 440 (DOCUMENTATION) to 1,460 characters (INVALID). 590 usable issues (13%) are longer than 4,000 characters, about 1,000 tokens at 4 characters per token. The prompt will need a cap (P3.2), and CPU latency grows with input length (P0.10).
9. **Recent issues are fewer and still settling.** About 950–1,200 usable issues a year in 2022–2025 drop to 461 in the first eleven months of 2026, and 26 issues are still waiting for triage. The newest 300 usable issues stretch over eight months (2026-03-13 to 2026-11-26).

## Consequences for Phase 2

| Step | What to do |
|---|---|
| P2.1 | Implement the precedence QUESTION > INVALID > DOCUMENTATION > BUG > ENHANCEMENT; the data confirms it is needed (330 conflicts). Leave issues without a category out (2,148 kept issues, mostly `status: duplicate`, `status: declined`, `for: external-project`, no labels). Decide whether `needsInfo` stays in v1 (then it needs label history from timelines) or moves to a later version. |
| P2.3 | Decide how the test set handles the QUESTION shift. Options: report QUESTION separately on an older window and keep the newest issues for the other four classes; or take the test set from the last 12–18 months with every question in that period and state the small sample with its confidence interval. Stratify by class either way, because INVALID alone is a third of the data. |
| P2.4 | Start from the 207 rule-1 pairs and hand-check a sample of 30 for precision. Rule 2 and a classic token for cross-references (ROADMAP P1.6) are optional extras now. |

## Method

Every query uses two views. `labelled` applies the label mapping and the precedence of DESIGN §8.1 and the exclusion rules of EVALUATION §2.1. `usable` keeps issues with no bot author, no excluded label and a category. A **kept** issue passes the exclusions but may have no category.

The views use the same lists as the Java code in the `issues` module: `NoiseFilter` for the exclusions (P2.2) and `LabelMapping` for the categories (P2.1). Section 10 shows the filter's effect step by step.

```sql
CREATE TEMP VIEW labelled AS
SELECT i.*,
       array_remove(ARRAY[
           CASE WHEN i.labels && ARRAY['type: bug', 'type: regression'] THEN 'BUG' END,
           CASE WHEN 'type: enhancement' = ANY (i.labels) THEN 'ENHANCEMENT' END,
           CASE WHEN i.labels && ARRAY['type: documentation', 'type: wiki-documentation'] THEN 'DOCUMENTATION' END,
           CASE WHEN 'for: stackoverflow' = ANY (i.labels) THEN 'QUESTION' END,
           CASE WHEN 'status: invalid' = ANY (i.labels) THEN 'INVALID' END
       ], NULL) AS categories,                                  -- every category an issue's labels point to
       CASE WHEN 'for: stackoverflow' = ANY (i.labels) THEN 'QUESTION'
            WHEN 'status: invalid' = ANY (i.labels) THEN 'INVALID'
            WHEN i.labels && ARRAY['type: documentation', 'type: wiki-documentation'] THEN 'DOCUMENTATION'
            WHEN i.labels && ARRAY['type: bug', 'type: regression'] THEN 'BUG'
            WHEN 'type: enhancement' = ANY (i.labels) THEN 'ENHANCEMENT'
       END AS category,                                         -- the one that wins by precedence
       i.labels && ARRAY['type: task', 'type: dependency-upgrade', 'type: epic',
                         'status: forward-port', 'status: back-port'] AS has_excluded_label
FROM issue i
WHERE i.repo = 'spring-projects/spring-boot';

CREATE TEMP VIEW usable AS
SELECT * FROM labelled WHERE NOT author_is_bot AND NOT has_excluded_label AND category IS NOT NULL;
```

## 1. Overview

```sql
SELECT count(*) AS issues, min(number) AS lowest_number, max(number) AS highest_number,
       min(created_at)::date AS first_created, max(created_at)::date AS last_created,
       count(*) FILTER (WHERE state = 'OPEN') AS open, count(*) FILTER (WHERE state = 'CLOSED') AS closed
FROM labelled;

SELECT coalesce(state_reason, '(none)') AS state_reason, count(*) AS issues
FROM labelled WHERE state = 'CLOSED' GROUP BY 1 ORDER BY 2 DESC;
```

| Issues | Numbers | First created | Last created | Open | Closed |
|---:|---|---|---|---:|---:|
| 20,000 | #29433–#52983 | 2022-01-16 | 2026-11-28 | 279 | 19,721 |

| State reason (closed) | Issues |
|---|---:|
| completed | 15,441 |
| not_planned | 4,102 |
| duplicate | 178 |

Almost everything is closed, so the final labels are in place. The 26 issues still `status: waiting-for-triage` are all open; the oldest is from 2026-03-11.

## 2. Labels

```sql
SELECT label, count(*) AS issues, round(100.0 * count(*) / (SELECT count(*) FROM labelled), 1) AS percent
FROM labelled, unnest(labels) AS label GROUP BY label ORDER BY issues DESC, label;

SELECT cardinality(labels) AS labels, count(*) AS issues FROM labelled GROUP BY 1 ORDER BY 1;
```

| Label | Issues | % |
|---|---:|---:|
| type: dependency-upgrade | 6,095 | 30.5 |
| status: forward-port | 4,792 | 24.0 |
| type: task | 4,454 | 22.3 |
| type: bug | 2,148 | 10.7 |
| status: invalid | 1,927 | 9.6 |
| type: documentation | 1,556 | 7.8 |
| status: team-only | 1,222 | 6.1 |
| status: superseded | 1,221 | 6.1 |
| type: enhancement | 1,122 | 5.6 |
| for: external-project | 992 | 5.0 |
| status: declined | 715 | 3.6 |
| status: duplicate | 695 | 3.5 |
| for: stackoverflow | 459 | 2.3 |
| type: regression | 322 | 1.6 |
| theme: aot | 145 | 0.7 |
| theme: modularization | 122 | 0.6 |
| theme: observability | 108 | 0.5 |
| status: pending-design-work | 102 | 0.5 |
| type: wiki-documentation | 93 | 0.5 |
| for: upgrade-attention | 73 | 0.4 |
| 22 rarer labels | 49 or fewer each | ≤ 0.2 |

385 issues have no label, 10,891 have one, 8,424 have two, 288 have three and 12 have four. `status: waiting-for-feedback` is not in the list at all (finding 4).

## 3. Exclusions

```sql
SELECT count(*) FILTER (WHERE author_is_bot) AS bot_authors,
       count(*) FILTER (WHERE has_excluded_label) AS excluded_label,
       count(*) FILTER (WHERE has_excluded_label AND category IS NOT NULL) AS excluded_but_categorised,
       count(*) FILTER (WHERE has_excluded_label AND category IS NOT NULL AND 'status: forward-port' = ANY (labels))
           AS of_them_forward_ports,
       count(*) FILTER (WHERE NOT author_is_bot AND NOT has_excluded_label) AS kept
FROM labelled;

SELECT label, count(*) AS issues FROM labelled, unnest(labels) AS label
WHERE label IN ('type: task', 'type: dependency-upgrade', 'type: epic', 'status: forward-port', 'status: back-port')
GROUP BY label ORDER BY issues DESC;
```

| Bot authors | With an excluded label | Excluded but categorised | Of them forward ports | Kept |
|---:|---:|---:|---:|---:|
| 0 | 13,147 | 2,592 | 2,567 | 6,853 |

| Excluded label | Issues |
|---|---:|
| type: dependency-upgrade | 6,095 |
| status: forward-port | 4,792 |
| type: task | 4,454 |
| status: back-port | 28 |
| type: epic | 6 |

Nearly all "excluded but categorised" issues are forward ports: copies of a bug or enhancement for another branch. They carry the category of the original, so keeping them would count the same issue twice.

## 4. Categories

```sql
SELECT cardinality(categories) AS categories, count(*) AS issues
FROM labelled WHERE NOT author_is_bot AND NOT has_excluded_label GROUP BY 1 ORDER BY 1;

SELECT category, count(*) AS issues, round(100.0 * count(*) / sum(count(*)) OVER (), 1) AS percent
FROM usable GROUP BY 1 ORDER BY 2 DESC;

SELECT array_to_string(categories, ' + ') AS combination, category AS winner, count(*) AS issues
FROM usable WHERE cardinality(categories) > 1 GROUP BY 1, 2 ORDER BY 3 DESC;

SELECT coalesce(label, '(no labels)') AS label, count(*) AS issues
FROM labelled LEFT JOIN LATERAL unnest(labels) AS label ON true
WHERE NOT author_is_bot AND NOT has_excluded_label AND category IS NULL
GROUP BY 1 ORDER BY 2 DESC LIMIT 8;
```

| Categories per kept issue | Issues |
|---:|---:|
| 0 | 2,148 |
| 1 | 4,375 |
| 2 | 330 |

| Category (usable issues, after precedence) | Issues | % |
|---|---:|---:|
| INVALID | 1,594 | 33.9 |
| ENHANCEMENT | 1,104 | 23.5 |
| BUG | 985 | 20.9 |
| DOCUMENTATION | 563 | 12.0 |
| QUESTION | 459 | 9.8 |

| Conflict | Winner by precedence | Issues |
|---|---|---:|
| QUESTION + INVALID | QUESTION | 322 |
| BUG + INVALID | INVALID | 6 |
| DOCUMENTATION + INVALID | INVALID | 2 |

| Most common labels on kept issues without a category | Issues |
|---|---:|
| status: duplicate | 609 |
| status: declined | 541 |
| for: external-project | 413 |
| (no labels) | 385 |
| status: superseded | 330 |
| status: waiting-for-triage | 26 |

These stay out of classification, as EVALUATION §2.1 says. `for: external-project` (the problem belongs to another project) is close to INVALID in spirit; P2.1 can decide whether to map it.

## 5. Flags

```sql
SELECT count(*) FILTER (WHERE 'type: regression' = ANY (labels)) AS regression,
       count(*) FILTER (WHERE 'status: waiting-for-feedback' = ANY (labels)) AS waiting_for_feedback,
       count(*) FILTER (WHERE 'status: duplicate' = ANY (labels) OR state_reason = 'duplicate') AS duplicate
FROM usable;
```

| `regression` | `waiting-for-feedback` (needsInfo proxy) | Duplicate |
|---:|---:|---:|
| 175 | 0 | 56 |

175 regressions (18% of the 985 bugs) are enough to report the `regression` flag. `needsInfo` has no ground truth in the current labels (finding 4).

## 6. Text lengths

```sql
SELECT count(*) FILTER (WHERE body IS NULL OR body = '') AS empty_bodies,
       percentile_disc(0.5) WITHIN GROUP (ORDER BY length(coalesce(body, ''))) AS body_p50,
       percentile_disc(0.9) WITHIN GROUP (ORDER BY length(coalesce(body, ''))) AS body_p90,
       percentile_disc(0.99) WITHIN GROUP (ORDER BY length(coalesce(body, ''))) AS body_p99,
       max(length(coalesce(body, ''))) AS body_max,
       count(*) FILTER (WHERE length(coalesce(body, '')) > 6000) AS body_over_6000,
       percentile_disc(0.5) WITHIN GROUP (ORDER BY length(title)) AS title_p50,
       max(length(title)) AS title_max
FROM labelled;

SELECT category,
       percentile_disc(0.5) WITHIN GROUP (ORDER BY length(coalesce(body, ''))) AS body_p50,
       percentile_disc(0.9) WITHIN GROUP (ORDER BY length(coalesce(body, ''))) AS body_p90,
       count(*) FILTER (WHERE length(coalesce(body, '')) > 4000) AS over_4000
FROM usable GROUP BY 1 ORDER BY 1;
```

All lengths are in characters.

| | Median | 90th percentile | 99th percentile | Max |
|---|---:|---:|---:|---:|
| Body, all issues | 72 | 2,033 | 13,068 | 65,229 |
| Title, all issues | 46 | | | 454 |

4,102 bodies are empty and 580 are longer than 6,000 characters. The all-issue median is low because forward ports and dependency upgrades have almost no body.

| Usable issues by category | Body median | Body 90th percentile | Longer than 4,000 |
|---|---:|---:|---:|
| BUG | 1,089 | 5,656 | 154 |
| DOCUMENTATION | 440 | 2,123 | 18 |
| ENHANCEMENT | 488 | 2,036 | 26 |
| INVALID | 1,460 | 7,461 | 297 |
| QUESTION | 1,416 | 8,640 | 95 |

## 7. Issues over time

```sql
SELECT extract(year FROM l.created_at)::int AS year, count(*) AS issues,
       count(*) FILTER (WHERE u.id IS NOT NULL) AS usable,
       count(*) FILTER (WHERE u.category = 'BUG') AS bug,
       count(*) FILTER (WHERE u.category = 'ENHANCEMENT') AS enhancement,
       count(*) FILTER (WHERE u.category = 'DOCUMENTATION') AS documentation,
       count(*) FILTER (WHERE u.category = 'QUESTION') AS question,
       count(*) FILTER (WHERE u.category = 'INVALID') AS invalid
FROM labelled l LEFT JOIN usable u ON u.id = l.id
GROUP BY 1 ORDER BY 1;
```

| Year | Issues | Usable | BUG | ENH | DOC | QUESTION | INVALID |
|---|---:|---:|---:|---:|---:|---:|---:|
| 2022 (from Jan 16) | 3,719 | 1,055 | 225 | 228 | 126 | 115 | 361 |
| 2023 | 4,643 | 1,209 | 241 | 252 | 108 | 144 | 464 |
| 2024 | 4,010 | 943 | 167 | 171 | 116 | 140 | 349 |
| 2025 | 4,247 | 1,037 | 202 | 341 | 144 | 53 | 297 |
| 2026 (to Nov 28) | 3,381 | 461 | 150 | 112 | 69 | 7 | 123 |

The other four categories hold steady from year to year; QUESTION collapses after 2024 (finding 3).

## 8. Time split preview

The planned split takes the newest usable issues for testing (EVALUATION §2.2). This query shows what that would give on today's data, before any stratification.

```sql
WITH ranked AS (
    SELECT category, created_at, row_number() OVER (ORDER BY created_at DESC) AS newest_first FROM usable
), split AS (
    SELECT *, CASE WHEN newest_first <= 300 THEN '1 test' WHEN newest_first <= 500 THEN '2 dev' ELSE '3 train' END AS part
    FROM ranked
)
SELECT part, count(*) AS issues, min(created_at)::date AS from_date, max(created_at)::date AS to_date,
       count(*) FILTER (WHERE category = 'BUG') AS bug, count(*) FILTER (WHERE category = 'ENHANCEMENT') AS enhancement,
       count(*) FILTER (WHERE category = 'DOCUMENTATION') AS documentation,
       count(*) FILTER (WHERE category = 'QUESTION') AS question, count(*) FILTER (WHERE category = 'INVALID') AS invalid
FROM split GROUP BY part ORDER BY part;
```

| Part | Issues | From | To | BUG | ENH | DOC | QUESTION | INVALID |
|---|---:|---|---|---:|---:|---:|---:|---:|
| Test (newest 300) | 300 | 2026-03-13 | 2026-11-26 | 110 | 66 | 41 | 5 | 78 |
| Dev (next 200) | 200 | 2025-12-15 | 2026-03-13 | 47 | 52 | 35 | 3 | 63 |
| Train (the rest) | 4,205 | 2022-01-17 | 2025-12-15 | 828 | 986 | 487 | 451 | 1,453 |

The planned test mix was BUG 80 · ENHANCEMENT 70 · DOCUMENTATION 50 · QUESTION 50 · INVALID 50. The four main categories are available in the newest period (DOCUMENTATION is close); QUESTION is not (finding 3). The train pool of 4,205 issues is now ample for few-shot examples and the kNN baseline.

## 9. Duplicates

```sql
WITH duplicates AS (
    SELECT * FROM labelled WHERE 'status: duplicate' = ANY (labels) OR state_reason = 'duplicate'
)
SELECT (SELECT count(*) FROM duplicates) AS duplicates,
       (SELECT count(*) FROM duplicates WHERE 'status: duplicate' = ANY (labels)) AS by_label,
       (SELECT count(*) FROM duplicates WHERE state_reason = 'duplicate') AS by_state_reason,
       (SELECT count(*) FROM duplicates d WHERE EXISTS (SELECT 1 FROM issue_comment c WHERE c.issue_id = d.id)) AS with_comments,
       (SELECT count(*) FROM issue_comment c JOIN duplicates d ON d.id = c.issue_id) AS comments;

SELECT author_association, count(*) AS comments
FROM issue_comment c JOIN labelled d ON d.id = c.issue_id
WHERE 'status: duplicate' = ANY (d.labels) OR d.state_reason = 'duplicate'
GROUP BY 1 ORDER BY 2 DESC;

WITH refs AS (
    SELECT DISTINCT d.id, d.created_at,
           coalesce((regexp_match(c.body, 'duplicate (?:of|by) #([0-9]+)', 'i'))[1],
                    (regexp_match(c.body, 'github\.com/spring-projects/spring-boot/issues/([0-9]+)'))[1])::int AS ref
    FROM issue d JOIN issue_comment c ON c.issue_id = d.id
    WHERE 'status: duplicate' = ANY (d.labels) OR d.state_reason = 'duplicate'
)
SELECT count(*) FILTER (WHERE ref IS NOT NULL) AS references_found,
       count(DISTINCT id) FILTER (WHERE ref IS NOT NULL) AS duplicates_with_a_reference,
       count(*) FILTER (WHERE EXISTS (SELECT 1 FROM issue o WHERE o.number = ref AND o.created_at < refs.created_at)) AS valid_pairs,
       count(DISTINCT id) FILTER (WHERE EXISTS (SELECT 1 FROM issue o WHERE o.number = ref AND o.created_at < refs.created_at))
           AS duplicates_with_a_valid_pair,
       count(*) FILTER (WHERE ref < (SELECT min(number) FROM issue)) AS older_than_window,
       count(*) FILTER (WHERE EXISTS (SELECT 1 FROM issue o WHERE o.number = ref AND o.created_at >= refs.created_at))
           AS newer_than_duplicate,
       count(*) FILTER (WHERE ref >= (SELECT min(number) FROM issue) AND NOT EXISTS (SELECT 1 FROM issue o WHERE o.number = ref))
           AS not_an_imported_issue
FROM refs;
```

| Duplicates | Marked by label | Closed as duplicate | With comments | Comments |
|---:|---:|---:|---:|---:|
| 722 | 695 | 178 | 643 | 1,636 |

| Comment author | Comments |
|---|---:|
| MEMBER | 885 |
| NONE | 492 |
| CONTRIBUTOR | 255 |
| COLLABORATOR | 4 |

Rule 1 finds 316 references in the comments of 302 duplicates (some name more than one issue):

| Where the referenced issue is | References |
|---|---:|
| In our database and older than the duplicate (**valid pair**) | 207 |
| Older than our window (number below #29433) | 78 |
| In our database but newer than the duplicate | 28 |
| Inside the window but not an imported issue (a pull request, or deleted) | 3 |

The 207 valid pairs come from 204 duplicates. Maintainers write more than half of the comments, so rule 2 (their `#N` references) can add more if the hand-check in P2.4 asks for it. Timeline cross-references would add candidates too, but our token can't see them yet (ROADMAP P1.6).

## 10. Noise filter: before and after

What each exclusion of EVALUATION §2.1 removes (ROADMAP P2.2). The steps run in `NoiseFilter`'s order: a bot author is reported before an excluded label.

```sql
SELECT count(*) AS imported,
       count(*) FILTER (WHERE author_is_bot) AS bot_authors,
       count(*) FILTER (WHERE NOT author_is_bot AND has_excluded_label) AS excluded_label,
       count(*) FILTER (WHERE NOT author_is_bot AND NOT has_excluded_label) AS kept,
       count(*) FILTER (WHERE NOT author_is_bot AND NOT has_excluded_label AND category IS NULL) AS no_category,
       (SELECT count(*) FROM usable) AS usable
FROM labelled;
```

| Step | Removed | Left |
|---|---:|---:|
| Entries GitHub returned (issues and pull requests) | | 23,077 |
| Pull requests, skipped by the import | 3,077 | 20,000 |
| Bot authors (`NoiseFilter`, `BOT_AUTHOR`) | 0 | 20,000 |
| Excluded labels (`NoiseFilter`, `EXCLUDED_LABEL`) | 13,147 | **6,853 kept** |
| No category label (`LabelMapping` returns empty) | 2,148 | **4,705 usable** |

The noise filter keeps 34% of the imported issues, and a category is known for 69% of those. In the end 24% of the issues, or 20% of everything GitHub returned, can be used to measure classification. The filter's biggest single effect is on forward ports: 2,567 issues carry a category but are copies of another issue (section 3).
