# Final README (P8.8) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A README a stranger understands in two minutes, with the setup guide moved unchanged to `docs/OPERATIONS.md`.

**Architecture:** Documentation only. A small Node script in the session's scratchpad plays the part of the tests: it checks links, anchors, word count, headings, images and the disproved claims. It fails before the change and passes after. Screenshots come from the public demo through headless Chrome.

**Tech Stack:** Markdown on GitHub, Mermaid, Node 24 (checker only, not committed), Chrome headless, `.\mvnw.cmd verify`.

**Spec:** [2026-12-06-final-readme.md](2026-12-06-final-readme.md)

## Global Constraints

- English, in the project's style: short sentences, lists over long paragraphs.
- No issue text in the repository. The screenshots show only what the public demo already shows.
- The setup text moves as it is: only heading levels and relative link targets may change.
- No new measurements: every number above "Getting started" comes from `docs/EVALUATION.md` or a document it links.
- Above "Getting started": under about 700 words; tables, code blocks and images not counted.
- The README keeps a `## Getting started` heading: the demo's notice links to `ai-issue-triage#getting-started` (`fragments/page.html:53`).
- `.\mvnw.cmd verify` stays green. Maven runs from PowerShell only (a hook blocks it in Bash).
- The working tree also holds an uncommitted change that isn't P8.8's: a page-loading bar (`static/css/app.css`, `templates/fragments/page.html`, `static/js/progress.js`, `IssuesControllerTests.java`, one line in ROADMAP's P8.7 notes). P8.8 doesn't edit, commit or discard any of it.
- Nothing is committed or pushed without the author's word. The commit at the end holds P8.8's files only.

## Review Focus

1. **A pointer to a moved section that the recon missed,** anywhere in the repository, the app included. The demo's "Run it yourself" link must still land on `#getting-started`. Covered by checks 2 and 5 (Task 1).
2. **Relative links inside the moved text.** `OPERATIONS.md` sits one folder below the README, so `docs/DESIGN.md` becomes `DESIGN.md` and `compose.prod.yaml` becomes `../compose.prod.yaml`. Covered by check 1 over `OPERATIONS.md` (Task 1).
3. **GitHub anchor slugs for headings with punctuation,** such as "Switching on a hosted model (optional, costs money)", whose slug is `#switching-on-a-hosted-model-optional-costs-money`. Covered by check 1 (Task 1); `#8-experiment-log` on the current README is its first real case.
4. **Image names and alt text.** Windows ignores case and GitHub doesn't. Covered by check 6 (Task 3).
5. **A screenshot taken too early or showing too much:** a similar-issues tab still loading, a signed-in name, a `localhost` address. Covered by Task 3, steps 3 and 4.

---

### Task 1: Move the setup guide to `docs/OPERATIONS.md`

**Files:**
- Create: `<scratchpad>/check-docs.mjs` (not committed), `docs/OPERATIONS.md`
- Modify: `README.md:100-346` and the Documentation table, `CLAUDE.md:57,58,60,61`, `docs/DESIGN.md:633`, `docs/DATA.md:11`, `docs/adr/0009-free-by-default-local-models.md:18`, `scripts/demo-snapshot.sql:6`

**Interfaces:**
- Produces: `node <scratchpad>/check-docs.mjs <repo root>`. It prints `FAIL [check N] <file>:<line> <message>` per problem, then `<n> problems` and exit code 1, or `OK` and exit code 0. Check 4 always prints `words above Getting started: <n>`.
- Produces: `docs/OPERATIONS.md` with the anchors `#commands`, `#signing-in-as-a-reviewer`, `#receiving-github-webhooks-optional`, `#syncing-on-a-schedule-optional`, `#metrics-logs-and-dashboards-optional`, `#switching-on-a-hosted-model-optional-costs-money`, `#running-in-docker-optional` and `#deploying-the-demo`.

- [ ] **Step 1: Write the checker.** Fenced code blocks are skipped everywhere. It runs these checks:
  1. **Links:** checks every relative link and image in `README.md`, `docs/OPERATIONS.md`, `CLAUDE.md`, `docs/DESIGN.md`, `docs/DATA.md` and `docs/adr/0009-free-by-default-local-models.md`:
     - the target exists, and the case matches exactly against the directory listing;
     - a `#anchor` matches a heading's GitHub slug in the target. The slug is the heading lowercased, with every character that isn't a letter, digit, space, `-` or `_` removed, and spaces turned into `-`. A repeated heading gets `-1`, `-2` and so on.
  2. **Pointers:** no tracked `*.md`, `*.sql`, `*.html`, `*.java` or `*.yml` file contains `README, "`, `as documented in the README` or `` `--limit=20000` (README) ``. This excludes `docs/ROADMAP.md` and `docs/specs/`, whose done-notes are dated history.
  3. **Claims:** `README.md` doesn't contain `calibrated confidence`, `LLM judge over the top candidates`, `Nothing is posted without approval` or `vector search + LLM judge`.
  4. **Words:** counts the words in `README.md` above `## Getting started`. Table rows, code blocks, image lines and the badge line don't count. It fails above 700.
  5. **Headings:** `README.md` has these `##` headings in this order: What you'll see, Results, How it works, Tech stack, Key decisions, Limitations, How I used AI tools, Getting started, Documentation, Data and licence.
  6. **Images:** `README.md` shows exactly `docs/images/issue-page.png`, `issues-list.png`, `review-queue.png` and `dashboard.png`, each with alt text that isn't empty. Each file exists, and the case matches exactly.
  7. **Moved headings:** `docs/OPERATIONS.md` has Commands, Signing in as a reviewer, Receiving GitHub webhooks (optional), Syncing on a schedule (optional), Metrics, logs and dashboards (optional), Switching on a hosted model (optional, costs money), Running in Docker (optional) and Deploying the demo. `README.md` has none of the seven moved headings.
  8. **Unchanged move:**
     - The original lines are `git show HEAD:README.md`, from after `## Getting started` up to `## Documentation`.
     - Every non-empty, non-heading line of them appears in `OPERATIONS.md` in the same order.
     - Link targets `](...)` are left out of the comparison.

- [ ] **Step 2: Run it on the current tree.**
  Run: `node <scratchpad>/check-docs.mjs C:/Users/Ivana/source/repos/ai-issue-triage`
  Expected: FAIL on checks 2, 3, 4, 5, 6, 7 and 8. Check 1 has no problems, because `#getting-started` and `docs/EVALUATION.md#8-experiment-log` resolve. If check 1 fails here, the slug rule is wrong: fix the checker, not the docs.

- [ ] **Step 3: Create `docs/OPERATIONS.md`.**
  - It starts with `# Operations` and one line: everything needed to run, operate and deploy the project, with the short version in the [README](../README.md).
  - `## Commands` holds the README's Getting started code block (lines 100–143), unchanged.
  - Then come the seven sections from lines 144–346, in the README's order, raised from `###` to `##`.
  - Re-base every relative link by one folder.

- [ ] **Step 4: Cut the README.**
  - Delete lines 144–346.
  - Replace the body of `## Getting started` with one line: `The full guide, with every command: [docs/OPERATIONS.md](docs/OPERATIONS.md).` (Task 2 writes the quick path).
  - Add a row to the Documentation table: `| [OPERATIONS](docs/OPERATIONS.md) | Every command, signing in as a reviewer, webhooks, the scheduled sync, metrics, a hosted model, Docker, deploying the demo |`.

- [ ] **Step 5: Point the old references at OPERATIONS.** Each keeps its sentence; only the pointer changes.

  | File | New pointer |
  |---|---|
  | `CLAUDE.md:57` | `see [OPERATIONS](docs/OPERATIONS.md#receiving-github-webhooks-optional)` |
  | `CLAUDE.md:58` | `see [OPERATIONS](docs/OPERATIONS.md#syncing-on-a-schedule-optional)` |
  | `CLAUDE.md:60` | `see [OPERATIONS](docs/OPERATIONS.md#running-in-docker-optional)` |
  | `CLAUDE.md:61` | `see [OPERATIONS](docs/OPERATIONS.md#deploying-the-demo)` |
  | `docs/DESIGN.md:633` | `[OPERATIONS, "Deploying the demo"](OPERATIONS.md#deploying-the-demo) has the steps.` |
  | `docs/DATA.md:11` | `` Import with `--limit=20000` ([OPERATIONS](OPERATIONS.md#commands)) `` |
  | `docs/adr/0009…:18` | `as documented in [OPERATIONS](../OPERATIONS.md#switching-on-a-hosted-model-optional-costs-money)` |
  | `scripts/demo-snapshot.sql:6` | `-- docs/OPERATIONS.md, "Deploying the demo", has every step. …` (the rest of the line unchanged) |

- [ ] **Step 6: Run the checker.**
  Expected: checks 1, 2, 7 and 8 pass. Checks 3, 4, 5 and 6 still fail, because the README's top part is Task 2's and the images are Task 3's.

### Task 2: Rewrite the README's reader part

**Files:**
- Modify: `README.md`, everything above `## Getting started`, the Getting started body, and the "How AI tools were used" section (replaced by "How I used AI tools")

**Interfaces:**
- Consumes: the checker (Task 1) and the Documentation row (Task 1).
- Produces: image references to the four `docs/images/*.png` paths named in check 6, which Task 3 creates.

- [ ] **Step 1: Check what the diagram claims.**
  - Find which job types the queue runs, and what starts a reply draft (`git grep -n "JobType\|enum .*Job" src/main/java`, then the reply controller).
  - Expected: the queue embeds, classifies and looks for similar issues, and a reviewer starts a reply draft on the issue page.
  - Whatever the code says, the diagram follows it. Record what changed as a `Ruling:`.
- [ ] **Step 2: Write the README top part in the order the spec gives** (spec, "The README, in order"), with these rulings:
  - **Intro:** one sentence on what it is and that it is measured against the maintainers' labels. The "Why" section's point (thousands of issues labelled by the maintainers are real ground truth) becomes the second sentence. "What it does" and "Why" go.
  - **Status:** one line, e.g. `Phase 8 (polish and launch) is almost done: see [ROADMAP](docs/ROADMAP.md).`
  - **The three corrections** (spec, "Corrections") appear where their topic does:
    - the confidence in Limitations;
    - the similar issues in the diagram and Limitations;
    - "nothing is ever posted; an approved reply is copied by hand" in the issue-page caption.
  - **Headings** are spelled as check 5 lists them, with a straight apostrophe in "What you'll see".
  - **Demo:** the demo link and the cold start, "about 80 seconds" (82 s measured, ADR-0015). Then `![…](docs/images/issue-page.png)`, with a one-line caption on the decision panel.
  - **What you'll see:** three bullets, each followed by its screenshot:
    - the issues list (the model's answer next to the maintainers' label);
    - the review queue (least certain first, accept or correct, "Next in queue →");
    - the dashboard.
    - *Ruling:* the review queue takes the issue page's bullet, because the issue page already has the top screenshot.
  - **Results:** the table unchanged, the line about EVALUATION and the Eval workflow, and three findings:
    - the local model beats keyword rules at $0 (0.502 against 0.302);
    - structured output took invalid answers from 24% to 0%;
    - bigger isn't better on a laptop (8B 0.455 against 0.519 on dev, at 2.7× the latency).
  - **How it works:** the Mermaid diagram with Step 1's fixes, the duplicate node labelled `Similar issues<br/>vector search`, then "Details: DESIGN".
  - **Tech stack:** *Ruling:* kept, though the spec's order leaves it out. It costs no words, since tables aren't counted, and it is what a Java recruiter scans for. The UI row becomes `Thymeleaf + htmx, one own stylesheet, no build step`.
  - **Key decisions:** the spec's six lines, linked:
    - `docs/adr/0009-free-by-default-local-models.md` and `0010-default-local-model.md`;
    - `0003-postgresql-with-pgvector.md` and `0005-postgres-backed-job-queue.md`;
    - `0004-spring-ai-for-llm-integration.md`. Check that it describes the gateway and the budget cap; if not, link DESIGN's section that does.
    - `0008-modular-monolith-enforced-boundaries.md`;
    - `0006-server-side-ui-thymeleaf-htmx.md` and `0016-own-stylesheet-with-design-tokens.md`;
    - `0014-prompt-injection-relies-on-review.md`.
  - **Limitations:** the spec's seven lines.
  - **How I used AI tools:** the spec's five lines, as the author approved them.
  - **Getting started:**
    - the prerequisites (JDK 25, Docker Desktop, Ollama with `llama3.2`, a `GITHUB_TOKEN` for the import);
    - the quick path: build and test, import a small sample, embed, classify a few, start the app;
    - the link to OPERATIONS.
    - Every command string is copied from OPERATIONS or `CLAUDE.md`; only argument values such as `--limit` may differ. No timing that the docs don't already state.
- [ ] **Step 3: Cross-check every number above Getting started** against its source, and grep `docs/EVALUATION.md` for each one:

  | Number | Source |
  |---|---|
  | 0.057, 0.302, 0.303, 0.472, 0.502 | the Results table, EVALUATION §8 |
  | 24% → 0% | old README:78 |
  | 0.455 vs 0.519, 2.7× | old README:80, ADR-0010 |
  | INVALID 0.039 vs 0.315 | old README:81, ROADMAP P5 notes |
  | 66% in the top 10 | old README:83 |
  | 2 of 28 | old README:84 |
  | about half of 24 | old README:25, ADR-0014 |
  | 82 s | ADR-0015:70 |
  | no threshold reaches 95% | old README:79 |

  Expected: every number found in its source. A mismatch is fixed in the README, never in the source.
- [ ] **Step 4: Run the checker.**
  Expected: only check 6 fails (four images missing). Check 4 prints a count ≤ 700.

### Task 3: Take the four screenshots

**Files:**
- Create: `docs/images/issue-page.png`, `docs/images/issues-list.png`, `docs/images/review-queue.png`, `docs/images/dashboard.png`

**Interfaces:**
- Consumes: the image paths in the README (Task 2).

- [ ] **Step 1: Check that the demo runs P8.7.**
  - Request `https://ai-issue-triage-latest.onrender.com/issues` with `curl --max-time 150` until it answers 200. The first request may take about 80 s.
  - Then check that the HTML has `class="sidebar"`.
  - Expected: found. If it isn't, stop and ask the author to redeploy on Render (Manual Deploy → Deploy latest reference). That step is theirs.
- [ ] **Step 2: Pick the issue for `issue-page.png`.** It needs a short title, a model answer and similar issues. Record its number in the ledger.
- [ ] **Step 3: Take each screenshot as an anonymous visitor, at laptop width.**
  - Command:
    ```
    "/c/Program Files/Google/Chrome/Application/chrome.exe" --headless=new --hide-scrollbars --user-data-dir=<scratchpad>/chrome-shots --window-size=1280,800 --virtual-time-budget=10000 --screenshot=C:/Users/Ivana/source/repos/ai-issue-triage/docs/images/<name>.png <url>
    ```
  - The URLs are `/issues/<n>`, `/issues`, `/queue` and `/dashboard`.
  - Expected: four PNG files, 1280×800.
  - *Fallback,* if headless Chrome fails: the browser pane's zoom action, which saves a PNG. Record a `Ruling:`.
- [ ] **Step 4: Look at each PNG.**
  - Expected:
    - the P8.7 look;
    - the similar-issues tab shows a list, not a loading placeholder;
    - no signed-in name, no `localhost`, nothing cut off in the middle of a panel.
  - Retake any that fail, with a longer time budget.
- [ ] **Step 5: Run the checker.**
  Expected: `OK`.

### Task 4: Close the step

**Files:**
- Modify:
  - `docs/ROADMAP.md`: tick P8.8 and add its notes; line 19 becomes `| 8. Polish and launch | 9 | 8 |` and line 20 `**70** | **69**`;
  - `docs/specs/2026-12-06-final-readme.md`: status `implemented`, with a link to this plan;
  - `notes-bg/narachnik.md`: git-ignored, in Bulgarian.

- [ ] **Step 1: ROADMAP.**
  - P8.8's done-note says:
    - that the author chose screenshots over a GIF or video;
    - the README's length before and after;
    - the word count;
    - the three corrections;
    - the move to OPERATIONS;
    - the demo date of the screenshots;
    - that "understands in 2 minutes" was checked by a reading proxy (≤ 700 words, about 3 minutes at 250 words a minute), not by a stranger.
  - Edit only P8.8's lines and the two table rows; the P8.7 line about `progress.js` stays as it is.
- [ ] **Step 2: Spec status, and narachnik notes.** The notes cover what changed and why, the three corrections, and how to walk someone through the README in an interview.
- [ ] **Step 3: Run the checker.**
  Expected: `OK`.
- [ ] **Step 4: Verify.**
  - Run in PowerShell, in the background: `Set-Location C:\Users\Ivana\source\repos\ai-issue-triage; .\mvnw.cmd clean verify`.
  - Expected: `BUILD SUCCESS`.
  - A failure in the page-loading bar's files is reported to the author, not fixed here.
- [ ] **Step 5: Final self-review.** Review the whole diff as code-reviewer.md describes: no subagents unless the author asks. Go through the five Review Focus lines one by one.
- [ ] **Step 6: Commit, only when the author says "commit".**
  - Stage by path:
    - `README.md`, `docs/OPERATIONS.md`, `docs/images/`;
    - `CLAUDE.md`, `docs/DESIGN.md`, `docs/DATA.md`, `docs/adr/0009-free-by-default-local-models.md`, `scripts/demo-snapshot.sql`;
    - both spec files.
  - Stage `docs/ROADMAP.md` without the P8.7 `progress.js` hunk:
    1. Save `git diff docs/ROADMAP.md` to the scratchpad.
    2. Delete that hunk from the copy.
    3. Run `git apply --cached`.
  - Expected:
    - `git diff --cached --stat` lists only P8.8's files;
    - `git diff --stat` still lists the page-loading bar's files and the ROADMAP line;
    - the message goes through `git commit -F` from Bash: `docs: rewrite the README for a first-time reader and move setup to OPERATIONS (P8.8)`.
