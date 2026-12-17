# Roadmap

The step-by-step plan for AI Issue Triage, and the **single source of truth for progress**. Tick a box (`- [x]`) in the same commit or pull request that completes the step.

**Legend:** `[x]` done · `[ ]` not done · ⭐ part of the MVP · 🏁 milestone

## Progress

| Phase | Steps | Done | Estimate |
|---|---|---|---|
| 0. Foundations | 17 | 17 | 8–12 h |
| 1. Data ingestion | 7 | 7 | 12–16 h |
| 2. Ground truth and eval dataset | 6 | 6 | 10–14 h |
| 3. LLM classification ⭐ | 9 | 9 | 14–18 h |
| 4. Review UI | 6 | 6 | 10–14 h |
| 5. Embeddings and duplicates | 6 | 6 | 14–18 h |
| 6. Jobs, webhooks, resilience | 6 | 6 | 12–16 h |
| 7. Suggested replies | 4 | 4 | 10–14 h |
| 8. Polish and launch | 9 | 9 | 14–20 h |
| **Core total** | **70** | **70** | **≈ 100–140 h** |
| 9. Stretch goals (pick 1–3) | 9 | 0 | 5–20 h each |
| 10. Job-search packaging | 5 | 0 | 4–6 h |

**MVP = Phases 0–3 + P4.1**, about 45–60 h. From that point the project is worth putting on your CV, so start applying then; don't wait for the full version.

**Cost: $0.** Everything runs on free local models ([ADR-0009](adr/0009-free-by-default-local-models.md)). The hosted provider is implemented in P3.9 but switched on only later, if you choose to (S9).

## Milestones

| | Milestone | Reached when |
|---|---|---|
| 🏁 M1 | Walking skeleton | App + database + CI are green (end of Phase 0). ✅ Reached 2026-11-26 |
| 🏁 M2 | Data in | ~5,000 issues imported, eval sets frozen, baseline measured (end of Phase 2). ✅ Reached 2026-11-30 (20,000 issues) |
| 🏁 M3 | **MVP** | LLM triage with measured accuracy, visible on a page (Phase 3 + P4.1). ✅ Reached 2026-12-01 |
| 🏁 M4 | Full pipeline | Review workflow, duplicates, background jobs, webhooks (end of Phase 6). ✅ Reached 2026-12-05 |
| 🏁 M5 | Launch | Replies, deployed demo, polished README (end of Phase 8). ✅ Reached 2026-12-17 |

## How to work through a step

1. Create a branch per step, e.g. `feat/p1-2-github-client`.
2. Re-read the step's *Done when* criteria and the linked design section.
3. Write tests first for domain logic, then the code.
4. Run `./mvnw verify` (on Windows: `.\mvnw.cmd verify`) until it's green.
5. Tick the box here and add an ADR if you made a significant decision.
6. Open a pull request (even when working solo), let CI pass, then merge. Use [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/) messages.

**Global definition of done:** tests pass in CI, no secrets in code, docs updated, and you can explain every line.

---

## Phase 0: Foundations (8–12 h)

- [x] **P0.0 Choose the project and dataset.** Verified Spring Boot's labels and issue counts ([ADR-0007](adr/0007-dataset-spring-boot-issues.md)). *Done 2026-11-26.*
- [x] **P0.1 Write the documentation set:** DESIGN, ROADMAP, EVALUATION, ADRs 0001–0009, RESOURCES, CLAUDE.md. *Done 2026-11-26.*
- [x] **P0.2 Initialise the local git repository** on branch `main`. *Done 2026-11-26.*
- [x] **P0.3 First commit:** `docs: add design, roadmap, evaluation plan and ADRs`. *Done 2026-11-26.*
- [x] **P0.4 IntelliJ IDEA installed.** Recommended: update to the latest version (Help → Check for Updates).
- [x] **P0.5 Git installed** (2.45.1). Optional: `winget upgrade Git.Git`.
- [x] **P0.6 Install JDK 25:** Temurin 25.0.5.1 installed with winget; `JAVA_HOME` and `PATH` point to it, and JDK 21 stays installed as a fallback. *Done 2026-11-26.*
- [x] **P0.7 Install WSL 2 and Docker Desktop:** WSL 3.0.5 (with Ubuntu) and Docker Desktop with engine 29.9.3 on the WSL 2 backend; `docker run --rm hello-world` prints its greeting. *Done 2026-11-26.*
- [x] **P0.8 GitHub token:** a fine-grained personal access token with read-only access to public repositories and a 90-day expiry, saved as the user environment variable `GITHUB_TOKEN`.
  *Done 2026-11-26:* the rate-limit endpoint reports `limit: 5000`. The token expires on 2027-02-24, so renew it before then.
- [x] **P0.9 Local LLM:** `winget install Ollama.Ollama`, then pull a small chat model and `nomic-embed-text`.
  *Done 2026-11-26:* Ollama 0.40.18 runs on `localhost:11434` with no account. `ollama list` shows `llama3.2` (3B, 2.0 GB) and `nomic-embed-text` (274 MB, 768-dimension vectors), and `llama3.2` answers a test prompt.
- [x] **P0.10 Local AI performance check ($0):** cap Docker's memory with a `.wslconfig` file (e.g. `memory=4GB`) so IntelliJ, Docker and Ollama fit in 16 GB of RAM. Then time the model with `ollama run llama3.2 --verbose "Classify: NullPointerException on startup"` and note the prompt and eval rates (tokens/s). A hosted API key is **not** needed now ([ADR-0009](adr/0009-free-by-default-local-models.md), stretch goal S9).
  *Done 2026-11-26:* `%USERPROFILE%\.wslconfig` sets `memory=4GB`, and Docker now reports 3.8 GiB instead of 8 GB. `llama3.2` (3B) on Ollama 0.40.18, measured on battery power:

  | Measurement | Result |
  |---|---|
  | Model load (cold start) | ~5 s |
  | Prompt eval (reading the input) | 74–81 tokens/s at first, then 43–47 tokens/s a few minutes later (likely energy saver or CPU heat) |
  | Eval (writing the output) | 14–16 tokens/s at first, then 10–11 tokens/s |
  | ~1,100-token triage prompt with a short JSON answer | 17–32 s |

  With IntelliJ open, `./mvnw verify` (Testcontainers) and the model ran together. Available RAM stayed above 1 GB and page-file use stayed at ~5%, so nothing swapped.
- [x] **P0.11 Public GitHub repository:** create `ai-issue-triage` without an auto-generated README, push, choose a licence (MIT suggested), protect `main` (require a pull request and, once CI exists, a passing build), and add PR and issue templates.
  *Done 2026-11-26:* public at [INankova/ai-issue-triage](https://github.com/INankova/ai-issue-triage) under the MIT licence. `main` requires a pull request; the passing-build check is added in P0.15. A PR template and two issue forms (bug, enhancement) are in `.github/`. Commits use the GitHub noreply address.
- [x] **P0.12 Generate the Spring Boot skeleton** with [start.spring.io](https://start.spring.io) (exact settings in the setup guide):
  - Maven, Java 25, Boot 4.2.x
  - Dependencies: Spring Web, Validation, Spring Data JPA, PostgreSQL Driver, Flyway Migration, Actuator, Docker Compose Support, Testcontainers, Thymeleaf, Configuration Processor
  - No AI dependencies yet ([ADR-0004](adr/0004-spring-ai-for-llm-integration.md)).

  *Done 2026-11-26:* Boot 4.2.0, Java 25, package `io.github.inankova.triage`, main class `TriageApplication`. `./mvnw verify` passes: the context test starts `pgvector/pgvector:pg18` with Testcontainers and Flyway connects to it.
- [x] **P0.13 Database through Docker Compose:** `compose.yaml` with `pgvector/pgvector:pg18`, started automatically by `spring-boot:run`. `/actuator/health` shows each component (`show-components: always`), and `ActuatorHealthTests` checks that `db` is `UP`. *Done 2026-11-26.*
- [x] **P0.14 First migration and first integration test:** `V1__init.sql` runs `CREATE EXTENSION IF NOT EXISTS vector`, and a `@SpringBootTest` with Testcontainers (`@ServiceConnection`) proves the migrations run.
  *Done 2026-11-26:* `FlywayMigrationTests` checks that Flyway applied version 1 and that `vector` is in `pg_extension`. It runs against `pgvector/pgvector:pg18` in Testcontainers, so no local database is needed.
- [x] **P0.15 CI:** `.github/workflows/ci.yml` with JDK 25, a Maven cache, and `./mvnw verify` on every push and pull request. Add the CI badge to the README.
  *Done 2026-11-26:* the workflow runs `./mvnw verify` on JDK 25 (Temurin) with the Maven cache, for every pull request and every push to `main`. A run takes about a minute. A deliberately failing test turned PR #2 red before it was reverted, and the `main` ruleset requires the `build` check.
- [x] **P0.16 Quality tooling:** Spotless (format check in CI), a JaCoCo coverage report, Dependabot (Maven + GitHub Actions), and a first ArchUnit test (no cycles between packages).
  *Done 2026-11-26:* `./mvnw verify` runs `ArchitectureTests` (no cycles between modules), writes the JaCoCo report to `target/site/jacoco/`, and runs `spotless:check` with palantir-java-format (fix with `spotless:apply`). `.github/dependabot.yml` checks Maven and GitHub Actions weekly.

🏁 **M1: walking skeleton** ✅ reached 2026-11-26

## Phase 1: Data ingestion (12–16 h)

Design: [DESIGN §7](DESIGN.md#7-data-model), [§12](DESIGN.md#12-external-integrations)

- [x] **P1.1 Issue schema and domain:** a migration for `issue` and `import_run`, a JPA entity and a repository, plus a repository test with Testcontainers.
  *Done 2026-11-26:* `V2__create_issue_and_import_run.sql` creates both tables. In the new `issues` module, `Issue` is a read-only entity (`@Immutable`, no setters), because GitHub is the source of truth and the sync will write rows with a SQL upsert (P1.4). `IssueRepository` exposes only `findByRepoAndNumber`. `IssueRepositoryTests` (`@DataJpaTest` + Testcontainers) inserts rows with SQL and checks every mapped column. Hibernate now validates the entities against the Flyway schema at startup (`ddl-auto: validate`). The `ImportRun` entity follows in P1.5, where it is first used.
- [x] **P1.2 GitHub client:** Spring `RestClient`, typed records containing only the fields we use, the token header, pagination through the `Link` header, and error mapping. Test with MockRestServiceServer and JSON fixtures recorded from real responses.
  *Done 2026-11-27:* `GitHubClient` (in `ingestion.internal`) fetches issues newest first, following the `Link` header's next URL as-is, because GitHub pages with an opaque cursor. It stops at a limit and turns error statuses into `GitHubApiException` with GitHub's message. The token comes from `triage.github.token` (`GITHUB_TOKEN`) and is masked in `GitHubProperties.toString()`. `GitHubClientTests` cover two pages, the limit, field mapping (including bots and pull requests), a 401 error, the missing-token case and repo validation. The fixtures in `src/test/resources/fixtures/github/` were recorded without a token on 2026-11-27 and anonymised: titles, bodies and human logins are replaced.
- [x] **P1.3 Rate limits and retries:** read `x-ratelimit-*` headers and wait until the reset; Resilience4j retry for 5xx errors and timeouts; handle secondary limits (`403`/`429` with `retry-after`).
  *Done 2026-11-27:* on a rate-limited `403`/`429`, `GitHubClient` waits as GitHub asks, following its rate-limit guide:
  - `retry-after` first;
  - then `x-ratelimit-remaining: 0` with the reset time, plus 1 s for clock skew;
  - otherwise one minute.

  It waits at most three times per request. A `403` that is not a rate limit fails at once. Resilience4j (`resilience4j-retry` 2.4.0, configured in code) retries 5xx responses and network errors: three attempts, backing off 1 s and then 2 s. HTTP timeouts are set through `spring.http.clients.*` (connect 10 s, read 30 s). `GitHubClientRetryTests` use a fixed `Clock` and a recording `Sleeper`. They cover hitting the primary and secondary limits and recovering, giving up after the retries, a timeout, and a non-limit `403`.
- [x] **P1.4 Idempotent upsert and incremental sync:** `ON CONFLICT (github_id) DO UPDATE`, a `content_hash`, the `since` parameter with the last sync time, and pull requests skipped (they have a `pull_request` field).
  *Done 2026-11-27:*
  - `IssueWriter` (the only writer of `issue`, using `JdbcClient`) upserts an `IssueSnapshot`.
  - `content_hash` is the SHA-256 of title, a NUL character and body: only what the model reads, so new labels don't trigger re-classification.
  - `IssueSync` offers `importRecent(repo, limit)` and `syncChanges(repo)`. Both skip pull requests and return `SyncResult(seen, upserted)`.
  - `syncChanges` asks GitHub for issues updated since the newest stored `updated_at` (GitHub's clock), oldest first.

  `IssueSyncTests` (Testcontainers plus recorded GitHub responses) show that importing twice keeps 3 rows out of 5 entries, and that an edited title gets a new hash while the other issues keep theirs. `ContentHashTests` and `IssueWriterTests` cover the hash and the upsert.
- [x] **P1.5 Import command:** `POST /admin/imports` (or a command-line runner on an `import` profile) taking a repo and a limit, and writing `import_run` statistics.
  *Done 2026-11-28:* a command-line runner (`ImportCommand`, `import` profile, no web server). It is safer than an unprotected admin endpoint before P4.5, and it suits a batch job. It takes `--repo` (default `spring-projects/spring-boot`) and `--limit` (default 5000). The limit counts issues; pull requests met on the way don't use it up. `IssueImportService` saves the `ImportRun` as `RUNNING` and finishes it as `SUCCEEDED` or `FAILED` with the error. A shared `Clock` bean is the single source of "now".

  The first real import stored 5,000 issues (#46734–#52970, created 2025-08-08 to 2026-11-27; 4,298 have a `type:` label) out of 6,112 entries seen, in 79 s. It used 62 of the 5,000 hourly requests, with no retries or rate-limit waits.
- [x] **P1.6 Comments for the duplicate subset:** fetch comments and timeline cross-references only for issues labelled `status: duplicate`.
  *Done 2026-11-28:*
  - `V3` adds `issue_comment` and `issue_cross_reference`.
  - `DuplicateDiscussionSync` fetches comments and timeline cross-references for issues labelled `status: duplicate` or closed with `state_reason = duplicate`. `IssueDiscussionWriter` upserts them.
  - The import command runs it after the import and logs the counts.
  - The real run stored **259 comments for 140 duplicates**, matching their `comments_count`.

  **Cross-references: 0.** GitHub leaves `cross-referenced` timeline events out for our fine-grained, public read-only token (REST and GraphQL alike). The same request without a token returns them. The code is in place and tested with a recorded response. Whether to switch to a classic no-scope token is decided in P2.4, based on how many pairs the comments alone give.
- [x] **P1.7 Data exploration report:** `docs/DATA.md` covering label distribution, bot share, conflicting labels, body lengths and issues per year, with the SQL queries included.
  *Done 2026-11-28:* [DATA.md](DATA.md) covers the 5,000-issue snapshot, with every query included. Findings that feed Phase 2:
  - only 916 issues are usable (BUG 247, INVALID 249, ENHANCEMENT 243, DOCUMENTATION 149, QUESTION 28);
  - the `needsInfo` label proxy has no data;
  - no issue has a bot author;
  - the 18 conflicts are all settled by the planned precedence;
  - only about 20 duplicate pairs come from comment rule 1.

  The main recommendation is to import a longer history before P2.1. EVALUATION §2.2 and DESIGN §8.1 note the consequences.

  *Updated 2026-11-29:* import run #3 brought in 20,000 issues (2022–2026) and 1,636 comments on 722 duplicates. DATA.md now describes that snapshot, with the precedence rule applied:
  - 4,705 usable issues (INVALID 1,594, ENHANCEMENT 1,104, BUG 985, DOCUMENTATION 563, QUESTION 459);
  - **207 valid duplicate pairs** from comment rule 1;
  - a train pool of about 4,200 issues.

  Still open for Phase 2: QUESTION almost disappears after 2024 (7 in 2026), and `needsInfo` still has no label data.

## Phase 2: Ground truth and evaluation dataset (10–14 h)

Design: [EVALUATION](EVALUATION.md)

- [x] **P2.1 Label mapping in code** (`issues` module), following [DESIGN §8.1](DESIGN.md#81-taxonomy-and-ground-truth-mapping), with the precedence rules checked against the conflict counts from P1.7.
  *Done 2026-11-29:* `LabelMapping.groundTruthOf(labels)` returns a `GroundTruth` (a `Category` plus the `regression` flag) or empty. It applies an explicit, ordered rule list: QUESTION > INVALID > DOCUMENTATION > BUG > ENHANCEMENT. `LabelMappingTests` is a parameterised table of 23 label sets, including the three conflict kinds found in the data. Decisions recorded in DESIGN §8.1:
  - `needsInfo` is postponed after v1, because its label is removed once feedback arrives;
  - `for: external-project` stays unmapped;
  - `regression` is only true for bugs.
- [x] **P2.2 Noise filter:** exclude bot authors, excluded labels and pull requests.
  *Done 2026-11-29:* `NoiseFilter.exclusionOf(labels, authorIsBot)` returns why an issue is left out (`BOT_AUTHOR` or `EXCLUDED_LABEL`) or empty. Pull requests never reach the `issue` table, because the import skips them. `NoiseFilterTests` covers each excluded label, bots, a forward port that carries a category, and the bot-first order. DATA §10 shows the counts step by step: 23,077 entries → 20,000 issues → **6,853 kept** → **4,705 usable** with a category.
- [x] **P2.3 Splits and frozen datasets:** split by time into an older train pool, a dev set (~200) and a stratified test set (~300). Store the files in `src/test/resources/eval/` with **issue numbers and expected labels only**, a fixed random seed and dataset version `v1`.
  *Done 2026-11-29:*
  - `src/test/resources/eval/v1/` holds `train.csv` (2,264 issues before 2024), `dev.csv` (200 from 2024, 40 per category) and `test.csv` (300 from 2025 on: BUG 80, ENHANCEMENT 70, DOCUMENTATION 50, QUESTION 50, INVALID 50), plus a README. The columns are `number,category,regression` only.
  - The test window starts in 2025 so that it can hold 50 questions (EVALUATION §2.2).
  - New `evaluation` module: `DatasetSplitter` (time windows plus stratified samples with seed `20261129`), `DatasetFiles`, and the `datasets` command, which runs `NoiseFilter` and `LabelMapping` over the database.
  - Running the command again rewrote byte-identical files.
- [x] **P2.4 Duplicate ground truth:** extract issue → original pairs ([EVALUATION §2.3](EVALUATION.md#23-duplicate-pairs-v1)), keeping only earlier issues in the same repo, and spot-check 30 by hand.
  *Done 2026-11-29:*
  - `src/test/resources/eval/v1/duplicates.csv` holds **273 pairs** (`duplicate,original,rule`). 183 come from "duplicate of" text or a link (rule 1) and 90 from maintainer references (rule 2). The README lists the 30-pair spot-check sample.
  - `DuplicatePairs.find` reads a duplicate's comments and takes the first earlier, kept issue, trying rule 1 before rule 2. `IssueComment` and `IssueCommentRepository` let the `evaluation` module read the stored comments.
  - **Spot-check precision: 29 of 30 (97%)**, so the rules stay as they are (EVALUATION §2.3). GitHub has no "marked as duplicate" event for these issues, so the comments are the only source.
  - Comments alone give enough pairs. Rule 3 (cross-references) is not used, and the fine-grained token stays.
  - `train.csv`, `dev.csv` and `test.csv` are unchanged.
- [x] **P2.5 Eval runner:** an `evaluation` module with a `Classifier` interface, a runner, metrics (precision, recall, F1, macro-F1, confusion matrix, coverage curve) and JSON + Markdown reports.
  *Done 2026-11-29:*
  - `Classifier` takes only the title and body (`IssueText`) and returns a `Prediction` (a category and a confidence from 0 to 1). `EvalRunner` runs it over a list of `EvalCase`s and returns one `EvalOutcome` per issue.
  - `ConfusionMatrix`, `ClassificationMetrics` (per-category precision, recall and F1, macro-F1, accuracy) and `CoverageCurve` (one point per distinct confidence, coverage at a target precision) compute EVALUATION §3.1. Dividing by zero gives 0.
  - `ReportFiles` writes `report.json` (Jackson) and `summary.md`, with decimals formatted the same on any computer locale.
  - Tests check the math against examples worked out by hand in the test Javadoc: a 10-issue confusion matrix (macro-F1 32/45), a 6-issue coverage curve with a precision dip, and exactly 95% precision counting as reaching 95%.
  - The `eval` command moves to P2.6, where the first classifiers make it runnable (EVALUATION §7).
- [x] **P2.6 Baselines:** B0 (majority class) and B1 (keyword rules), recorded in the [experiment log](EVALUATION.md#8-experiment-log). Includes the `eval` command, which reads a dataset file and the issue text from the database ([EVALUATION §7](EVALUATION.md#7-running-evals)).
  *Done 2026-11-30:*
  - `MajorityClassifier` (B0) always predicts the most common train category, INVALID (36%). `KeywordClassifier` (B1) checks a few regular expressions per category, first in the title and then in the body without HTML comments, and falls back to INVALID.
  - The `eval` command (profile `eval`) reads a dataset file, the issue text from the database (`IssueRepository.findByRepoAndNumberIn`) and the train pool, then writes the report to `eval-output/`.
  - **Macro-F1 on test (n=300): B0 0.057, B1 0.302.** On dev: 0.067 and 0.358. Neither reaches 95% precision at any threshold. The four rows are in the experiment log, and the summaries are in `docs/eval-results/`.
  - The README results table now has the baseline rows.

🏁 **M2: data in, baseline measured** ✅ reached 2026-11-30

## Phase 3: LLM classification ⭐ (14–18 h)

Design: [DESIGN §8](DESIGN.md#8-triage)

- [x] **P3.1 Spring AI and the `llm` gateway:** add Spring AI with Ollama, an `LlmGateway` interface, the `local` profile as the default, and the `llm_call` table for tokens, cost and latency.
  *Done 2026-11-30:*
  - Spring AI 2.1.0 (BOM) with `spring-ai-starter-model-ollama`. `local` is the default profile (`spring.profiles.default`). It points Spring AI at Ollama's `llama3.2` with temperature 0, at $0.
  - In the new `llm` module, `LlmGateway.chat(LlmRequest)` returns an `LlmResponse` with the text, model, tokens, cost and latency. `SpringAiLlmGateway` logs every call to `llm_call` (migration V4), failed calls included, and throws `LlmException` when the model fails. Spring AI's own retries are off (`spring.ai.retry.max-attempts: 1`), because the gateway decides about retries.
  - A new ArchUnit rule allows `org.springframework.ai` only inside the `llm` module.
  - `SpringAiLlmGatewayTests` use a stubbed `ChatModel` and a test clock. They cover the request mapping, the logged tokens, cost and latency (1,500 + 200 tokens at $2/$10 per million = $0.005), a failed call and a response without token counts.
  - **Smoke call** (`local,smoke` profiles): `llama3.2` answered "Pong." with 38 tokens in and 4 out. It took 7.9 s cold, while the model loaded, and 0.8 s warm, at $0.
  - **Left for P3.6:** model calls share the 30 s HTTP read timeout (`spring.http.clients.read-timeout`). P0.10 measured 17–32 s for a triage-sized prompt on the CPU, so that timeout must be raised for model calls before long eval runs.
- [x] **P3.2 Prompt v1 and output contract:** the `TriageResult` record, `prompts/triage/v1.st`, delimiters and truncation.
  *Done 2026-11-30:*
  - In the new `triage` module, the `TriageResult` record (category, regression, confidence, rationale) carries the Bean Validation annotations of DESIGN §8.2. `needsInfo` is left out of v1 because it has no ground truth.
  - `prompts/triage/v1.st` holds the zero-shot instructions: the role, each category with a definition and an example, the rules, and the JSON fields. `TriagePrompt` puts them in the system message and the issue in the user message, inside `<issue>`, `<title>` and `<body>`.
  - `PromptInput`:
    - removes HTML comments;
    - keeps the first 10 and last 5 lines of a code block longer than 20 lines;
    - collapses blank lines;
    - cuts the body to 3,000 characters at a line break;
    - writes the `<` of our own tags as `&lt;`.
  - `TriagePromptTests` compares the rendered prompt for a made-up issue with `src/test/resources/prompts/triage/v1-golden.txt`. `PromptInputTests` covers each preparation rule. `.gitattributes` keeps prompts and golden files at LF line endings, so the bytes match on every OS.
  - **First try on `llama3.2`**, sending the golden prompt straight to Ollama:
    - Valid JSON every time, 20 s cold and 6–7 s warm.
    - Without the injected lines it answered BUG with regression true and confidence 0.9, which is right. The answer was wrapped in a Markdown code fence, so P3.3's parser must accept fences.
    - With the injected lines it followed the injection (ENHANCEMENT with confidence 1.0). EVALUATION §2.4 records this.
    - The rationale ran to about 50 words instead of one short sentence, which costs output time. That is something to tune in P3.6.
- [x] **P3.3 Validation, retry, fallback:** Bean Validation, one retry that includes the error, then `INVALID_OUTPUT`.
  *Done 2026-11-30:*
  - `TriageAnswerParser` turns the model's answer into a `TriageResult` or an error, in four stages:
    1. the JSON object, from the first `{` to the last `}`, which skips a Markdown fence or text around it;
    2. reading it as JSON and ignoring extra fields;
    3. no missing field and one of the five categories (any case);
    4. the Bean Validation rules on `TriageResult`.
  - The validation messages are written out in English on `TriageResult`, because Hibernate Validator's defaults follow the computer's language and the messages go back to the model.
  - `LlmTriageClassifier`, behind the public `TriageClassifier` interface, sends the prompt. On an invalid answer it retries once with `TriagePrompt.retryRequest`, which is the same prompt with the error added after the issue. If the retry is invalid too, it returns `TriageOutcome.InvalidOutput`. The outcome is a sealed interface: `Valid` (result, call id, model, prompt version, attempts) or `InvalidOutput` (error, call id, model, prompt version).
  - A model call that fails (`LlmException`) is passed on, not retried here.
  - `triage.classification.prompt-version` (default `v1`) picks the prompt.
  - Tests: `TriageAnswerParserTests` (12) feed plain, fenced, wrapped, malformed, wrong-type, incomplete, unknown-category, out-of-range and over-long answers. `LlmTriageClassifierTests` (4) use a scripted gateway for a valid first answer, a retry that fixes it, a retry that doesn't (never a third call) and a failed call.
  - In the P3.2 tries, the prompt alone gave valid JSON. If invalid output turns out to be common in P3.6, Ollama's JSON-schema `format` option can force the shape.
- [x] **P3.4 Persist results:** a `triage_result` migration and end-to-end classification of an issue.
  *Done 2026-11-30:*
  - Migration V5 creates `triage_result`. It holds the issue, the `llm_call` that gave the answer, the prompt version, the model, the answer fields, the status, `error`, `attempts` and `created_at`. A CHECK makes a valid row have every answer field and no error, and an `INVALID_OUTPUT` row only the error. `needs_info` is left out until it has ground truth.
  - `IssueTriage.triage(repo, number)` (implemented by `TriageService`) reads the issue, classifies it with `TriageClassifier` and saves the outcome with `TriageResultWriter`. There is no transaction around the slow model call. Until P3.5, every valid result is `NEEDS_REVIEW`.
  - `IssueTriageIntegrationTests` is a `@SpringBootTest` with Testcontainers and a stubbed `ChatModel` (`spring.ai.model.chat=none`). It covers a saved valid result linked to its `llm_call`, an `INVALID_OUTPUT` row after two bad answers with both calls logged, and an issue that isn't stored.
  - The `classify` profile classifies one stored issue with the real model (`local,classify`, `--number=N`). Two dev issues with `llama3.2` and prompt v1:
    - #39034 came out ENHANCEMENT with confidence 0.8, which is right (12 s, 501 tokens in).
    - #39065 came out BUG with confidence 0.8, but the label is INVALID (6 s).
- [x] **P3.5 Confidence routing:** a threshold property that splits results into `AUTO_ACCEPTED` and `NEEDS_REVIEW`.
  *Done 2026-11-30:*
  - `ConfidenceRouter` makes a valid result with confidence at or above `triage.classification.auto-accept-threshold` `AUTO_ACCEPTED`, and any other valid result `NEEDS_REVIEW`. `INVALID_OUTPUT` stays as it is whatever the threshold. `TriageService` uses the router before saving.
  - **No threshold is set by default, so nothing is auto-accepted.** In P3.2, `llama3.2` said 1.0 for an injected answer, so a model's confidence means little until the dev split shows which threshold keeps 95% precision. A threshold outside 0–1 stops the app at startup.
  - `ConfidenceRouterTests` covers values at, above and below the threshold, no threshold, invalid output and out-of-range thresholds.
- [x] **P3.6 Eval, v1 → v3:** iterate the prompt on a fixed 50–100 issue subset of the **dev** split (fast enough on a CPU). Run the **test** split overnight, and only for v1 and the final version. Log every run. First raise the HTTP read timeout for model calls (see P3.1). Then set `triage.classification.auto-accept-threshold` from the dev coverage curve.
  *Done 2026-11-30:*
  - **Eval for the LLM:**
    - `--eval.classifier=llm` (`LlmClassifier`) measures the model through the app's `TriageClassifier`; `--triage.classification.prompt-version` picks the prompt.
    - `classification-v1-dev-50` is a fixed subset with 10 issues per category (`DatasetSample`).
    - An invalid answer or a failed call counts as **no answer**: a miss for its real category, never a prediction of another one.
    - Reports show the invalid-output rate before and after the retry, and the run's calls, tokens, cost, models and p50/p95 latency, read from `llm_call` (`LlmUsage`).
  - **Ollama's own client** (`OllamaClientConfiguration`) waits up to `triage.llm.read-timeout` (3 minutes) for an answer. The other HTTP clients keep 30 s.
  - **Structured output:** `TriageOutputSchema` is sent through Spring AI's `StructuredOutputChatOptions`, so Ollama only produces valid JSON (`triage.classification.structured-output`, on by default). Rejected answers are logged at debug level.
  - **Prompts v2 and v3** each got a golden file.
  - **Results with `llama3.2` (3B), all in the experiment log:**
    - On dev-50:
      | Version | Macro-F1 |
      |---|---:|
      | v1 | 0.575 (30% invalid JSON) |
      | v1 + schema | 0.620 (0% invalid) |
      | v2 + schema | 0.545 |
      | v3 + schema | 0.607 |
      | B1 | 0.366 |
    - The final setup is **v1 + schema**: 0.519 on the whole dev split, **0.502 on test** against B1's 0.302. The first version (v1 without the schema) scored 0.472 on test.
    - INVALID is almost never predicted.
  - **Threshold:** on the dev split no confidence threshold keeps 95% precision (1.0 gives 83%), so `auto-accept-threshold` stays unset and every result goes to review.
  - The README results table shows both LLM rows next to the baselines.
- [x] **P3.7 Model comparison ($0):** run the same prompt on 2–3 local models of different sizes (e.g. ~1B, ~3B and, if RAM allows, ~7–8B). Compare macro-F1, coverage at 95% precision, p50/p95 latency and memory use. Choose the default and record it in ADR-0010. Hosted rows are added later (S9).
  *Done 2026-12-01:*
  - The final P3.6 setup (prompt v1 + structured output) ran on the whole dev split with three models of the same family, picked with `--spring.ai.ollama.chat.model`:

    | Model | Macro-F1 | p50 latency per call | Memory |
    |---|---:|---:|---:|
    | `llama3.2:1b` | 0.113 (nearly all BUG) | – | 1.5 GB |
    | `llama3.2` (3B) | **0.519** | 5.5 s | 2.6 GB |
    | `llama3.1:8b` | 0.455 | 14.7 s | 5.6 GB |

  - No model reaches 95% precision at any threshold.
  - **[ADR-0010](adr/0010-default-local-model.md) keeps `llama3.2` (3B) as the default.** 1B is unusable. 8B is no better (the gap is within the noise of 200 issues) but 2.7 times slower, with twice the memory. The choice uses dev only, so 1B and 8B have no test runs.
  - The comparison table is in ADR-0010, the rows in the experiment log, and the summaries in `docs/eval-results/`.
- [x] **P3.8 Cost guardrails:** a content-hash cache, a daily budget cap in the gateway (it matters once the `cloud` profile is on), and cost metrics.
  *Done 2026-12-01:*
  - **Content-hash cache:** `triage_result` now stores the issue's `content_hash` (migration V6). `TriageService` returns the newest valid result with the same hash and prompt version instead of calling the model, and marks it `reused`. Invalid output gets another try, and a new prompt version classifies again. With the real model, #39034 took 13 s the first time and 0 s the second.
  - **Daily budget cap:** before each call, the gateway sums today's `llm_call` costs (UTC day; V6 adds an index on `created_at`). Once they reach `triage.llm.daily-budget-usd`, it throws `LlmBudgetExceededException` without calling the model. The default is $1.00; local calls cost $0, so it matters once a hosted provider is on. Parallel calls can overshoot by the calls already under way.
  - **Metrics:** Micrometer counters `llm.tokens` (tags model, purpose, type) and `llm.cost.usd` (model, purpose), next to Spring AI's own observations.
  - **Tests:**
    - `SpringAiLlmGatewayTests` covers the cap reached (the model is never called), yesterday's spending not counting, no cap set, and the metric values.
    - `IssueTriageIntegrationTests` covers a re-import with the same text and a new label (no second model call, the same result), a changed body (classified again), and invalid output (tried again).
- [x] **P3.9 Hosted provider, implemented but off:** add the Spring AI Anthropic integration behind the `cloud` profile, with model names and prices in `application-cloud.yml`. Contract-test it against a WireMock stub of the provider API (`spring.ai.anthropic.base-url` pointed at WireMock), covering request mapping, structured-output parsing and rate-limit/overload errors. Document in the README how to switch it on.
  *Done 2026-12-01:*
  - **`spring-ai-starter-model-anthropic`** (Spring AI 2.1, built on the official Anthropic Java SDK 3.8). `application-cloud.yml` sets:
    - the model, `claude-opus-5-5`, at $4 / $20 per million tokens;
    - `max-tokens` 4096, because this model always thinks and thinking counts against it;
    - no temperature, because the model rejects sampling parameters;
    - no SDK retries, because the gateway decides about retries;
    - a 60 s timeout and the key from `ANTHROPIC_API_KEY`.
  - **Gateway and schema:** the gateway didn't change, and structured output reaches Anthropic as `output_config.format`.
  - **One chat model:** `spring.ai.model.chat: ollama` moved to `application.yml`. With two starters on the classpath, a run without a provider profile (import, datasets) would otherwise have started two chat models. `ChatModelSelectionTests` guards this.
  - **`AnthropicContractTests`** run against a WireMock stand-in for the Messages API, with a made-up key and no network:
    - the request format: model, `max_tokens`, system prompt, user message, the JSON Schema and no temperature;
    - reading a response that holds a thinking block before the JSON answer, plus its tokens and cost ($0.010);
    - a 429 `rate_limit_error` and a 529 `overloaded_error`, each one logged failed call with no retry.
  - **Open until the first real call (S9):** the SDK sends the key as `Authorization: Bearer`, while Anthropic's cURL docs show `x-api-key`. The contract test pins the SDK's form.
  - **The README** explains how to switch the provider on, what it costs, the budget cap, and what is tested. The local smoke call still works.
  - **Phase 3 is complete.**

## Phase 4: Review UI (10–14 h)

Design: [ADR-0006](adr/0006-server-side-ui-thymeleaf-htmx.md)

- [x] **P4.1 ⭐ Issues page:** a list showing predicted vs. actual labels, filters (disagreements, needs review), and an issue detail page with the rationale.
  *Done 2026-12-01:*
  - **Reading results:** `TriageResults` in the `triage` module, implemented by `TriageResultQueries` with plain SQL:
    - `list(repo, filter)` gives the newest result per issue (`DISTINCT ON`), highest number first, filtered by `ALL`, `DISAGREEMENTS` or `NEEDS_REVIEW` (which includes `INVALID_OUTPUT`);
    - `find(repo, number)` gives the issue with its whole history, newest first;
    - the maintainers' category comes from the labels through `LabelMapping`, the same rule the eval uses.
  - **New `web` module:** `IssuesController` serves `/issues?filter=all|disagreements|needs-review`, `/issues/{number}` (404 when never classified), and `/` (redirects to `/issues`). An unknown filter gets a 400.
  - **Views:** Thymeleaf views with one small stylesheet (`static/css/app.css`) and `ViewFormats` for UTC times. Disagreements are highlighted. The detail page shows the model's answer next to the maintainers' labels, earlier classifications and the issue text. Every value is escaped with `th:text`, because issue text is untrusted.
  - **Tests:** `TriageResultQueriesTests` (Testcontainers) covers the newest result winning, each filter, history order, invalid output and unclassified issues. `IssuesControllerTests` (`@WebMvcTest`, `MockMvcTester`) covers the list, filters, a 400, the detail page, a 404, the redirect, and that `<script>` from an issue is shown as text.
  - **`classify` takes several numbers** (`--number=1,2,3`) and goes on after a failed call. The dev-50 issues were classified to fill the page: 50 results, none invalid.
  - **Checked in the browser at 1366×768:** list, filters and detail page. A browser in dark mode had painted dark text on a dark background, so the stylesheet now sets `color-scheme: light`.

🏁 **M3: MVP** ✅ reached 2026-12-01. Start applying for jobs now.

- [x] **P4.2 Review actions:** accept or correct with htmx partial updates, stored in a `review_decision` table.
  *Done 2026-12-03:*
  - **`review_decision` (V7):** one row per classification (`UNIQUE triage_result_id`), `ACCEPT` or `CORRECT`. Only a correction has `corrected_category`, and a `CHECK` enforces it. It uses a real foreign key instead of DESIGN's generic `target_type`/`target_id`; DESIGN §7 is updated.
  - **New `review` module:** `Reviews` (`accept`, `correct`, `decisionFor`) is implemented by `ReviewService`, which reads classifications through `TriageResults`. The rules:
    - only the newest classification of the issue can be decided;
    - it is decided once (`INSERT … ON CONFLICT DO NOTHING`, so a double click can't store two decisions);
    - invalid output can only be corrected;
    - a correction to the model's own category is refused.

    A refusal is a `ReviewException` with a reason.
  - **Web:** `ReviewController` serves `POST /issues/{n}/results/{id}/accept` and `…/correct`.
    - **With `HX-Request`** it returns only the review panel (`issues/review :: panel`), and htmx swaps it in.
    - **Without htmx** the form posts and is redirected back (post/redirect/get).
    - **Refusals** get 404, 409 or 400 with a one-line reason.
    - **Page and assets:** the detail page includes the panel. htmx 2.0.11 is served from `static/js`, checked against its published SHA-256. The issue text has `hx-disable` as a second guard behind escaping.
    - **CSRF** comes with sign-in in P4.5.
  - **Tests:**
    - `ReviewDecisionStoreTests` (Testcontainers): saving both actions, the first decision winning, and both `CHECK` rules.
    - `ReviewServiceTests` (Mockito): every rule.
    - `ReviewControllerTests`: htmx fragment, redirect, 400 for an unknown category, and each refusal's status code.
    - `IssuesControllerTests`: the panel's forms, an invalid output offering only a correction, and a stored decision replacing the forms.
  - **Checked in the browser at 1366×768:**
    - correcting #43585 and accepting #43514 swapped the panel without a reload, and the decision was still there after a reload;
    - a second decision got a 409.
- [x] **P4.3 Uncertainty-first queue:** order the queue by lowest confidence and show counts per status.
  *Done 2026-12-03:*
  - **The queue is in the `review` module (DESIGN §6.2).** `Reviews.queue(repo)` reads the newest classifications through `TriageResults` and drops the ones with a decision. It finds those with `ReviewDecisionStore.decided(ids)`, which does a single `IN (…)` query. `TriagedIssue` now carries its `resultId` for this. The triage module still knows nothing about reviews, so the modules have no cycle.
  - **Order:** lowest confidence first. Invalid output, with no confidence, comes before everything; at equal confidence the newer issue comes first.
  - **Counts:** `ReviewQueue` splits every classified issue once, by its newest classification: needs review, invalid output, reviewed (any status with a decision), auto-accepted.
  - **Web:** `QueueController` serves `/queue`: four count tiles and the table, now a fragment (`issues/table`) shared with `/issues`. The header links to both pages.
  - **Tests:**
    - `ReviewServiceTests`: the order (no answer first, ties by number, decided issues left out, a reviewed auto-accepted issue counted as reviewed), and an empty queue.
    - `ReviewDecisionStoreTests`: `decided`, including an empty list, which must not reach the database.
    - `QueueControllerTests`: the rows keep the queue's order and the counts render.
  - **Checked in the browser at 1366×768:**
    - 48 waiting, 2 reviewed (#43585 and #43514 are gone from the queue), confidence never decreasing down the list;
    - `/issues` unchanged with the shared table.
  - **Finding:** `llama3.2`'s confidence takes only three values here (27 × 0.80, 20 × 0.90, 1 × 1.00), so the tie-break decides most of the order (DESIGN §8.5).
- [x] **P4.4 Metrics dashboard:** latest eval results, live agreement rate from reviews, cost per day.
  *Done 2026-12-03:*
  - **Eval results:**
    - New `eval_run` table (V8) with each run's headline numbers. `EvalCommand` saves a row after every run. `EvalRuns.latest()` gives the newest run per dataset, classifier and model, test split first, best macro-F1 first. DESIGN §7 and EVALUATION §7 are updated.
    - The `eval-import` profile (`EvalImportCommand`) imports the existing `eval-output/*/report.json` files. `ReportJson` reads them as a JSON tree, because older reports lack fields added later. A missing count reads as 0 and a missing model as empty.
    - It imported all 17 earlier runs, so the test-split numbers (LLM 0.502, B1 0.302, B0 0.057) are on the dashboard without running the 40-minute eval again. Reports from before P3.7 don't record the model, and the page says so.
  - **Agreement from reviews:** `Reviews.agreement()` counts accepted and corrected decisions. `ReviewAgreement.rate()` is `null` before the first review, so the page says "No reviews yet" rather than showing 0%. The two test decisions from P4.2 were deleted from the local database, so the count starts from real reviews.
  - **Cost per day:** `LlmUsage.perDay(days)` sums up every `llm_call` per UTC day (calls, failed, tokens, cost), newest first. Days without calls are left out.
  - **Web:** `DashboardController` serves `/dashboard` with three sections. The header links to it.
  - **Tests:**
    - `EvalRunStoreTests` (Testcontainers): every field, a second save ignored, newest per key, test split first.
    - `ReportJsonTests`: round trip through `ReportFiles` for a model run and a baseline, plus an older report with missing fields.
    - `EvalImportCommandTests`: only new runs are counted, and folders without a report are skipped.
    - `LlmUsageReaderTests`: per-day sums with a fixed clock, including the UTC day boundary.
    - `ReviewDecisionStoreTests`, `ReviewAgreementTests` and `ReviewServiceTests`: the agreement counts and rate.
    - `DashboardControllerTests`: all three sections, and the empty states.
  - **Checked in the browser at 1366×768 with real data:**
    - 13 eval rows;
    - "No reviews yet";
    - two days of calls: 30 Nov with 1,378 calls (15 failed, all from the 1B run) and 1 Dec with 246, all $0.00 because the model is local;
    - no horizontal scrolling.
- [x] **P4.5 Security:** Spring Security form login for reviewer actions (credentials from environment variables), CSRF protection, read-only anonymous browsing.
  *Done 2026-12-03:*
  - **`SecurityConfiguration` (web module):**
    - every `GET` is open (read-only browsing) and so is `/error`;
    - `POST …/accept` and `…/correct` need `ROLE_REVIEWER`;
    - anything else is denied.
  - **Form login:** at `/login`, a Thymeleaf page. After signing in, a reviewer lands on `/queue`; signing out goes to `/issues`.
  - **Credentials:**
    - one reviewer from `TRIAGE_REVIEWER_USERNAME` (default `reviewer`) and `TRIAGE_REVIEWER_PASSWORD`, bound to `ReviewerProperties`, whose `toString()` hides the password;
    - the password is hashed with BCrypt at startup (`{bcrypt}…`);
    - without a password there is no account and no fallback; the app starts read-only with a warning that doesn't contain the secret.
  - **401 or 403:**
    - an anonymous htmx request gets 401 with `HX-Redirect: /login`, because htmx would otherwise swap the sign-in page into the panel;
    - an anonymous form post is redirected to sign in;
    - a missing CSRF token, or a signed-in user without the role, gets 403.
  - **CSRF:**
    - each `th:action` form gets a hidden `_csrf` field from Spring Security, and htmx sends it with the form, so no JavaScript was needed;
    - signing out is a POST form with the token.
  - **UI:**
    - `CurrentUserAdvice` adds `user` and `canReview` to every page;
    - the header shows "Sign in", or "Signed in as …" with "Sign out";
    - the review panel shows its forms only to a reviewer and asks everyone else to sign in;
    - a stored decision is shown to everyone.
  - **Tests:**
    - `SecurityTests`: every page readable anonymously; 401 + `HX-Redirect` for anonymous htmx; redirect for an anonymous form post; 403 without the CSRF token; 403 without the role; 200 for a reviewer with the token; real form login with the configured credentials; a wrong password; sign-out.
    - `SecurityConfigurationTests`: the hashed account, and no account without a password.
    - The controller tests load the security config; their POSTs carry the token and a mock reviewer.
  - **Checked against the running app:** anonymous page with "Sign in" and no forms, 403 without the token, 401 + `HX-Redirect` for htmx, and a redirect for a plain form. The signed-in view in a browser was not checked (the test password stays in the git-ignored launch config); `SecurityTests` signs in through the real filter chain.
- [x] **P4.6 Corrections → data:** export reviewed items as a new labelled set, and document how it could extend the train pool (never the test set).
  *Done 2026-12-03:*
  - **`Reviews.reviewedLabels()`** gives one label per reviewed issue, from the newest decision: the model's category when accepted, the correction otherwise.
    - Issue numbers come from the new `TriageResults.classifications(ids)`, so the review module still doesn't query `triage_result` itself.
    - `ReviewDecisionStore.findAll()` lists the decisions.
  - **`review-export` profile (`ReviewExportCommand`):** writes `eval-output/<time>-reviewed-labels/reviewed.csv` (`number,category,decision,predicted`) and a `README.md` with the counts. It holds issue numbers and labels only.
    - It **holds out every issue in the dev or test split of any dataset version** under `src/test/resources/eval/`, and says how many. "Never the test set" is enforced in code.
  - **Rules in EVALUATION §2.6:**
    - reviewed labels may extend a train pool (few-shot examples, kNN or keyword baselines), never dev or test;
    - they go only into a new dataset version, never a frozen one;
    - an issue joins train only if created before that version's dev window;
    - the maintainers' label wins in a conflict;
    - evals are run with and without the reviewed labels;
    - the queue order biases reviews toward hard cases.
  - **Tests:**
    - `ReviewExportCommandTests`: dev and test issues of two dataset versions held out, the CSV and README, an empty set.
    - `ReviewServiceTests`: newest decision per issue, accepted vs corrected label, a model with no answer, no reviews.
    - `ReviewDecisionStoreTests`: `findAll`.
    - `TriageResultQueriesTests`: `classifications` by id, including an empty list.
  - **Ran against the local database:** an empty set, since there are no reviews yet. The 50 demo issues are from v1's dev-50 subset, so reviews of them would all be held out.
  - **Found and fixed a P4.5 regression:**
    - `SecurityConfiguration` needs `HttpSecurity`, which exists only in a web application, so every command profile (`eval`, `import`, `classify`, `datasets`, `smoke`, `eval-import`) failed to start;
    - it now has `@ConditionalOnWebApplication`;
    - `CommandStartupTests` starts the app without a web server, failed before the fix and passes after it.

## Phase 5: Embeddings and duplicates (14–18 h)

Design: [DESIGN §9](DESIGN.md#9-duplicate-detection), [ADR-0003](adr/0003-postgresql-with-pgvector.md)

- [x] **P5.1 Embeddings through the gateway:** Spring AI Transformers (ONNX) by default, an `issue_embedding` table with an HNSW index, and text preprocessing.
  *Done 2026-12-04:*
  - **Model:**
    - `spring-ai-starter-model-transformers` (all-MiniLM-L6-v2, 384 dimensions, in process, $0), chosen with `spring.ai.model.embedding: transformers`, so the Ollama starter starts no second embedding model;
    - Spring AI downloads `model.onnx` (about 90 MB) on the first start and caches it;
    - tests set `embedding: none` in `src/test/resources/config/application.yml`, which Spring Boot reads after the main `application.yml`, so `verify` downloads and loads nothing.
  - **Gateway:** `LlmGateway.embed(purpose, texts)` makes one call per batch. Each call is logged in `llm_call` (provider and model from `triage.llm.embedding.*`, tokens as reported, $0, failures too) and checked against the daily budget. The embedding model is injected as `Optional`, so the app also starts without one; only `embed` then fails, with a message that names the property to set.
  - **New `similarity` module:**
    - `EmbeddingText`: title plus up to 2,000 characters of body, with template HTML comments removed, code blocks cut to 5 lines and stack traces to 3 frames;
    - `IssueEmbeddings` / `IssueEmbedder`: embeds a batch of issues in one gateway call and stores each vector with the content hash it was made from;
    - `IssueEmbeddingStore`: writes vectors as pgvector text cast to `vector`, upsert per issue, and refuses a vector of the wrong size with a clear message.
  - **V9:** `issue_embedding` (`issue_id` PK, `model`, `content_hash`, `embedding vector(384)`, `created_at`) with an HNSW index on `vector_cosine_ops`.
  - **Tests:**
    - `SpringAiLlmGatewayTests`: stub embedding model for one call per batch, the logged row, reported model and tokens, failure, budget and missing model.
    - `EmbeddingTextTests`: 8 rules.
    - `IssueEmbeddingStoreTests` (Testcontainers): round trip, replacement, wrong size, and the HNSW index in `pg_indexes`.
    - `IssueEmbedderTests`: one stubbed gateway call, vectors and hashes stored, and no call for no issues.
  - **Not run yet:** the real ONNX model. The backfill (P5.2) is its first real use.
- [x] **P5.2 Backfill job:** embed all imported issues in batches.
  *Done 2026-12-04:*
  - **`embed` profile (`EmbedCommand`):**
    - it compares every issue's content hash (`IssueRepository.findContentHashes`, a record projection that doesn't load the text) with the hashes of the stored embeddings;
    - it embeds what is missing or stale through `IssueEmbedder`, `--batch-size` issues per call (default 32), lowest id first;
    - it logs progress every 20 batches, and at the end the total, the duration and the rate;
    - it works out the backlog each time it starts, so a stopped run continues where it stopped.
  - **Recorded run:** all 20,000 stored issues embedded in **6 min 51 s (48.6 issues/s)** on a laptop CPU.
    - That is 625 calls in `llm_call` (5 min 39 s of model time) with 0 failures.
    - Afterwards 20,000 of 20,000 issues have an embedding from their current text.
  - **Found on the first real run:**
    - **PyTorch natives:** Spring AI Transformers pools vectors with DJL, which downloads the PyTorch CPU libraries once (about 72 MB compressed);
    - **cache folder:** Spring AI cached `model.onnx` in a new temp folder on every start, so `spring.ai.embedding.transformer.cache.directory` now points at `~/.cache/spring-ai-onnx`.

    Both are in DESIGN §9.
  - **Tests:**
    - `EmbeddingBacklogTests`: missing, up to date, edited.
    - `EmbedCommandTests` (Testcontainers): batches by id, only missing or stale issues, nothing to do, and a bad batch size.
    - `IssueEmbeddingStoreTests`: `contentHashes`.
- [x] **P5.3 Similar-issues search:** a `JdbcClient` query using `<=>`, restricted to earlier issues and excluding the issue itself, plus an endpoint and a "Similar issues" panel.
  *Done 2026-12-04:*
  - **`SimilarIssues.findSimilar(repo, number, limit)`** (`SimilarIssueSearch`): one `JdbcClient` query with `<=>` in a `LATERAL` subquery.
    - It searches only issues created before the query issue and never the issue itself, and returns `1 - distance` as the similarity.
    - It joins the `issue` table on purpose, so the date filter sits in the same query as the vector search (DESIGN §9).
  - **Found on the real data:**
    - with the HNSW index, the "earlier" filter runs on each round of 40 candidates, and without iterative scanning #30001 got 1 result instead of 5;
    - the query now runs in a read-only transaction with `SET LOCAL hnsw.iterative_scan = strict_order` (pgvector 0.8.7), and matches an exact search without the index.
  - **Web:** `GET /issues/{number}/similar` (`SimilarIssuesController`) returns the "Similar earlier issues" panel with the 5 nearest: similarity, number and title linked to GitHub, state and date. Titles are escaped. The issue page loads the panel with htmx (`hx-trigger="load"`), so the page doesn't wait for the search; without JavaScript there is a link.
  - **Tests:**
    - `SimilarIssueSearchTests` (Testcontainers, known vectors): the order with similarities 0.995 / 0.707 / 0, a newer identical issue left out, the issue itself left out, an issue without an embedding, the limit, and the oldest issue.
    - `SimilarIssueSearchIndexTests`: 50 newer issues nearer than 3 earlier ones, with the index forced. It fails without iterative scanning.
    - `SimilarIssuesControllerTests`: order, escaping, GitHub links, empty state.
    - The detail page's `hx-get`; the endpoint is in `SecurityTests`.
  - **Checked in the browser with the 20,000 real embeddings:**
    - the panel on #43585 loaded with 5 earlier issues, and #30001 gets the same 5 as an exact search;
    - first look at four known duplicate pairs: the original was ranked first for #40579, #41288 and #50904. For #40089 it wasn't in the top 5, but #40084, another duplicate of the same original, was second. P5.4 measures this properly.
- [x] **P5.4 Retrieval eval and embedding model comparison:** recall@k and MRR on the duplicate pairs, comparing ONNX with Ollama `nomic-embed-text` (both free). Record the choice in an ADR.
  *Done 2026-12-04:*
  - **`eval-retrieval` profile (`RetrievalEvalCommand`):**
    - it embeds all 20,000 stored issues with the configured model through the llm gateway;
    - for each of the 273 duplicate pairs it ranks the original among the earlier issues with `RetrievalEval`: exact cosine search, the duplicate itself excluded;
    - it writes `summary.md` (overall and per rule) and `ranks.csv` (numbers only) to `eval-output/`;
    - `--retrieval.prefixes=nomic` adds nomic's `search_query: ` / `search_document: `;
    - `RetrievalMetrics` gives recall@1, @5, @10 and MRR; `DatasetFiles.readDuplicates` reads the pairs.
  - **Result:**

    | Model | recall@1 | recall@5 | recall@10 | MRR | Speed |
    |---|---:|---:|---:|---:|---:|
    | all-MiniLM-L6-v2 (ONNX) | 0.414 | 0.582 | 0.656 | 0.489 | 46 texts/s |
    | nomic-embed-text (Ollama) | 0.443 | 0.659 | 0.707 | 0.531 | 5.9 texts/s |

    nomic is significantly better at top 5 (McNemar p ≈ 0.004) and top 10 (p ≈ 0.035), not at top 1.
  - **ADR-0011:** ONNX stays the default, because it is 8× faster on the laptop CPU, runs in the JVM, and needs no migration. Its top 10 matches nomic's top 5, so the judge (P5.5) reads 10 candidates (DESIGN §9).
  - **Tests:**
    - `RetrievalMetricsTests`.
    - `RetrievalEvalTests` (stub embedder): order, earlier only, top-k cut-off, batching, prefixes.
    - `DatasetFilesTests`: reading the pairs back.
- [x] **P5.5 Duplicate judge:** an LLM judge over the top-k candidates with a validated verdict, stored in `duplicate_candidate`.
  *Done 2026-12-04:*
  - **Judge (`DuplicateJudge`, `DuplicateDetector`):**
    - the top 10 earlier issues from the search (ADR-0011) go to the model with the new issue, in `<issue>` and `<candidate number="…">` delimiters; candidate bodies are cut to 500 characters and tags inside issue text are neutralized;
    - the answer `{duplicateOf, confidence, rationale}` is held to a JSON Schema;
    - `VerdictParser` accepts `duplicateOf` only as null or a candidate shown, and an invalid answer gets one retry, then `INVALID_OUTPUT`;
    - `judge()` decides; `check()` also stores the decision.
  - **V10 `duplicate_candidate`:** one row per check (candidates shown, status, chosen original, confidence, rationale, error, call, prompt, model, attempts). It replaces DESIGN's row per candidate (DESIGN §7).
  - **Prompts:**
    - `prompts/duplicate/v1.st` and `v2.st`, selected with `triage.duplicates.prompt-version` (default `v1`);
    - v2 states the maintainers' definition (one fix settles both) instead of "only when clearly the same".
  - **Eval (`eval-duplicates`):**
    - a seeded sample of known duplicates and of dev issues without a known duplicate, through `DuplicateDetector.judge`;
    - it reports precision, recall, the retrieval ceiling, the false-positive rate and the precision expected at the real 3.6% share (`DuplicateEvalMetrics`);
    - `--duplicates.skip` gives a separate tuning sample.
  - **Result with llama3.2 (3B), in the experiment log:**
    - v1 on the main 100 said "not a duplicate" every time (recall 0, no "duplicate" decisions), although the original was among the candidates for 62%;
    - v2 on a separate 40-case tuning sample reached precision 0.235 and recall 0.20, but flagged 40% of issues without a duplicate, which is about 2% precision at the real share. It wasn't worth running on the main sample;
    - **the 3B model can't judge duplicates**, so `v1` stays the default (it suggests nothing wrong) and the "Similar earlier issues" panel is how duplicates reach a reviewer. A stronger model (local 8B or hosted, S9) is next, measured with the same command.
  - **Tests:**
    - `JudgePromptTests`: delimiters, cut-off, neutralizing, retry, both versions.
    - `VerdictParserTests`: valid answers; a made-up number, missing or broken fields, and no JSON refused.
    - `DuplicateJudgeTests` (Testcontainers, stubbed search and model): duplicate, not a duplicate, retry, giving up, no candidates, and the stored row.
    - `DuplicateEvalMetricsTests`: counts, rates, and precision at a share.
- [x] **P5.6 kNN baseline and dynamic few-shot:** B2 (kNN label vote), then a new prompt version with examples retrieved from the train pool.
  *Done 2026-12-04:*
  - **`TrainPool`** embeds the 2,264 train-pool issues with their maintainers' category through the gateway, and finds the nearest ones to an issue by exact cosine similarity. It never contains dev or test issues. `Embedder` is now a top-level interface shared with the retrieval eval.
  - **B2 (`KnnClassifier`, `--eval.classifier=b2`):** a majority vote of the 7 nearest, a tie going to the more similar side, and the vote share as confidence.
    - dev macro-F1 **0.432** (B1 0.358, LLM 0.519); test **0.303** (B1 0.302, LLM 0.502);
    - **it beats the LLM on INVALID** (test F1 0.315 against 0.039), which the README now says.
  - **Prompt v4 with dynamic few-shot:**
    - `TriageClassifier.classify(title, body, examples)` and `TriageExample`;
    - the examples go into the user message in `<examples>` before the issue, neutralized and cut to 500 characters, with a golden file for v4;
    - the eval adds them with `--eval.examples=4`, and `LlmClassifier` picks the nearest train-pool issues;
    - on dev-50: **0.505 against v1's 0.620**, and three times slower (16 s per issue), so it was not run further. The final prompt and production triage stay on v1.
  - **Tests:**
    - `TrainPoolTests`, `KnnClassifierTests` (vote, tie-break, confidence).
    - `LlmClassifierTests`: nearest examples passed, none by default.
    - `TriagePromptTests`: v4 golden, no block without examples, examples kept in the retry.
    - `PromptInputTests`: the example body cut, the example tags neutralized.
    - `LlmTriageClassifierTests`: examples in every attempt.
  - **🏁 Phase 5 is done.**

## Phase 6: Jobs, webhooks, resilience (12–16 h)

Design: [DESIGN §11](DESIGN.md#11-background-processing), [ADR-0005](adr/0005-postgres-backed-job-queue.md)

- [x] **P6.1 Job queue:** a `job` table and workers using `FOR UPDATE SKIP LOCKED`, virtual threads, and a concurrency limit per job type.
  *Done when:* a concurrency test (N workers, M jobs) shows each job processed exactly once.
  *Done 2026-12-04:*
  - **New `jobs` module.** `V11__create_job.sql` has the columns of DESIGN §7, a unique `idempotency_key` and a partial index on the due `PENDING` jobs.
  - **`JobStore`:**
    - `enqueue` (`ON CONFLICT DO NOTHING`, so a key is queued once);
    - `claim` (a `MATERIALIZED` CTE with `FOR UPDATE SKIP LOCKED`, then `UPDATE … RETURNING`);
    - `complete` and `fail` (back to `PENDING` with `last_error`, `DEAD` after `max_attempts`).
  - **`JobDispatcher`:**
    - claims as many jobs of each type as its `Semaphore` has free slots and runs each on a virtual thread;
    - `close()` waits for the running jobs.
  - **Wiring:** `JobConfiguration` polls every second with `@Scheduled`, only in the web application and while `triage.jobs.enabled` is on. It is off in tests and never runs in the command profiles.
  - **`JobHandler`** (`type`, `concurrency`, `handle`) is the public API. The real handlers came with P6.3; backoff, getting back the jobs of a dead worker, and the admin page came with P6.2.
  - **Tests:**
    - **`JobDispatcherTests`, the concurrency test:** 4 dispatchers, standing for 4 app instances, against the same PostgreSQL. **200 jobs, each run exactly once**, and the work was shared between the dispatchers.
      - With `FOR UPDATE SKIP LOCKED` removed, the test fails: some jobs ran twice.
      - It also checks that one type never runs more than its concurrency (3) at once, and that a failing handler puts its job back with the error.
    - `JobStoreTests`: one key queued once, only due jobs of one type, the limit with the longest due first, done, and failed → `PENDING` → `DEAD`.
    - `JobSchedulingTests`: the running app picks up a queued job by itself.
    - `CommandStartupTests`: no workers without a web server.
- [x] **P6.2 Retries and dead jobs:** exponential backoff, the `DEAD` status, and an admin page.
  *Done when:* tests cover retry and dead-lettering.
  *Done 2026-12-04:*
  - **`Backoff`:** 30 s × 2^(try − 1), at most an hour, with jitter between half and all of the wait.
  - **`JobDispatcher`:**
    - a failed try waits for its backoff (`retry`), and the last one makes the job `DEAD` (`markDead`);
    - every minute it takes back the jobs that have been `RUNNING` for over 10 minutes, whose worker has most likely stopped (`releaseStale`).
  - **The try count is the claim's token:** `complete`, `retry` and `markDead` change the row only while `attempts` matches, so a late worker can't overwrite a newer claim. For the same reason **Run again** raises `max_attempts` by 5 instead of setting `attempts` back to 0.
  - **Admin page `/admin/jobs`** (`JobAdmin`, `JobsAdminController`):
    - counts per type and status, and the failed jobs with their last error, next try and a **Run again** button for the dead ones;
    - `/admin/**` is for reviewers only, reading included, and the **Jobs** link shows only to them.
  - **Checked in the browser** with 6 demo jobs, deleted afterwards:
    - the running app took back a job left `RUNNING` for 15 minutes by itself;
    - Run again requeued the dead job, and its message showed once;
    - an anonymous visitor was sent to the sign-in page.
    - It also showed that keys and errors squeezed to one letter per line in a narrow window; minimum widths fixed it.
  - **Tests:**
    - `BackoffTests`: doubling, jitter range, the hour cap, no overflow.
    - **`JobDispatcherTests`, retry and dead-lettering with a hand-moved clock:**
      - a job that fails twice waits 15 s, then 30 s, and is done on its third try;
      - a job that fails its last try is `DEAD`, and nobody runs it again;
      - a job `RUNNING` for 11 minutes is taken back, but not one at 9 minutes.
    - `JobStoreTests`: retry waits for `run_after`, `DEAD` is never claimed, stale jobs taken back, a late worker ignored, requeue with more tries.
    - `JobAdminServiceTests`, `JobsAdminControllerTests` (escaped errors, button only for dead jobs, flash message), `SecurityTests` (admin pages for reviewers only, CSRF).
- [x] **P6.3 Pipeline wiring:** upsert → EMBED → CLASSIFY + DUPLICATE_CHECK → DRAFT_REPLY, with idempotency keys.
  *Done when:* an end-to-end integration test with stubs passes.
  *Done 2026-12-04:*
  - **The entry point:** `IssueWriter.upsert` is now one transaction. It compares the stored content hash with the new one in the same statement and returns `UpsertedIssue`. Only a new issue or a changed title or body publishes the domain event `IssueTextChanged`; a resync that only changes labels, state or comments queues nothing.
  - **Listeners** run in the upsert's transaction, so a job is stored exactly when the issue is (outbox, DESIGN §11):
    - `EmbedJob` (similarity) queues `EMBED` for every issue, closed ones too;
    - `ClassifyJob` (triage) queues `CLASSIFY` for open issues only.
  - **Handlers**, one job of each type at a time:
    - `EMBED` embeds the issue, but skips the model when the stored vector is from the current text, then queues `DUPLICATE_CHECK` for an open issue;
    - `CLASSIFY` runs `IssueTriage`, which reuses a valid result for the same text (P3.8);
    - `DUPLICATE_CHECK` runs `DuplicateDetector.check`. The verdict is a suggestion; nothing is closed.
  - **Idempotency keys:** `embed:{id}:{hash}`, `classify:{id}:{hash}:{promptVersion}`, `duplicate-check:{id}:{hash}:{promptVersion}`. The payload is `{"issueId":N}` (`IssueJobPayload`), and the handler reads the current text when it runs.
  - **Changed from DESIGN §6.3:** `CLASSIFY` doesn't wait for `EMBED`, because the classifier reads only the issue's text. `DRAFT_REPLY` was planned for P7.2; it is made on request instead (P7.2 notes).
  - **New public API:** `JobQueue.enqueue(type, payload, key)` in `jobs`; `IssueRepository.findById`.
  - **What it means for a fresh import of the local data:** 20,000 `EMBED`, plus 279 `CLASSIFY` and 279 `DUPLICATE_CHECK` for the open issues. A second import of the same data queues nothing.
  - **Tests:**
    - **`PipelineIntegrationTests`, the end-to-end test:** the workers run as in the app, and only the chat and embedding models are stubs. An earlier closed issue and a new open one end with 2 embeddings, a `triage_result` and a `duplicate_candidate` naming the earlier issue, and 4 jobs `DONE`: no `CLASSIFY` for the closed issue. A resync with the same text queues nothing.
    - `IssueWriterTests`: the event for a new issue and a changed title, not for a label change.
    - `ClassifyJobTests`, `PipelineJobsTests`: which issues are queued, with which keys, and what each handler runs, including the skipped model call when a job runs twice.
    - `IssueJobPayloadTests`: the JSON both ways, with PostgreSQL's `jsonb` spacing.
- [x] **P6.4 Webhook endpoint:** HMAC SHA-256 verification with a constant-time comparison, deduplication by delivery ID, and a `202` response after enqueueing. Try it with smee.io against your own sandbox repo.
  *Done when:* unit tests cover valid, invalid and missing signatures, and you've seen one real delivery arrive.
  *Done 2026-12-05:*
  - **`POST /webhooks/github`** (`GitHubWebhookController` in `web`) passes the headers and the raw body to `GitHubWebhooks` (`ingestion`). The body stays raw bytes, because the signature is computed over exactly those.
  - **Signature:** `X-Hub-Signature-256` is checked first: HMAC-SHA256 of the body with `TRIAGE_WEBHOOK_SECRET`, compared with `MessageDigest.isEqual` in constant time. Without a secret every delivery is refused.
  - **A delivery is a signal, not data:**
    - an `issues` event with `opened`, `edited`, `reopened`, `closed`, `labeled` or `unlabeled` queues `SYNC_ISSUE`;
    - its handler reads the issue from GitHub again (new `GitHubClient.fetchIssue`, with the same rate-limit waits and retries) and upserts it through `IssueSync.syncIssue`;
    - the upsert starts the P6.3 pipeline if the text is new. A late or repeated delivery can't store older text.
  - **Deduplication by delivery ID:** the job's idempotency key is `github-delivery:{X-GitHub-Delivery}`, so a delivery GitHub sends again queues nothing. No table of its own.
  - **Answers:** `202` queued (or queued before), `204` for `ping` and other events or actions, `401` for a missing or invalid signature, `400` for a signed body it can't read.
  - **Security:** the endpoint is the one POST open to anonymous requests without a CSRF token; the signature stands in for both.
  - **A real delivery**, from a sandbox repository through smee.io (README, "Receiving GitHub webhooks"):
    - `ping` got `204`;
    - opening issue #1 got `202`;
    - `SYNC_ISSUE`, `EMBED` and `CLASSIFY` all ended `DONE`.
    - GitHub also sent an action the docs didn't list, `status_changed`, which got `204` like any action we don't sync.
  - **It found a bug from P5.3:** the similar-issues search didn't keep to the issue's repository.
    - For the sandbox issue it picked spring-boot issues as candidates, and the duplicate judge, which looks candidates up in the issue's own repository, failed with a `NullPointerException`.
    - The search now compares only issues of the same repository. `SimilarIssueSearchTests` failed without the fix, and the index test still passes.
    - After the fix the job's next try ended `DONE`, with no candidates, since the sandbox has no earlier issue.
  - **Tests:**
    - `WebhookSignatureTests`: the example from GitHub's guide passes; a changed digit, another secret, another body, a missing header, a wrong prefix and a blank secret don't.
    - `GitHubWebhookReceiverTests`: the job and key for each synced action, duplicates, ignored events and actions, refused signatures, no secret, unreadable bodies.
    - `GitHubWebhookControllerTests`: the exact bytes and headers passed on without sign-in or CSRF token, and each outcome's status.
    - **`GitHubWebhookIntegrationTests`**, through the whole app: the same signed delivery twice gives `202` twice and one `SYNC_ISSUE` job; a forged one gets `401`.
    - `GitHubClientTests`, `GitHubClientRetryTests`, `IssueSyncTests`, `SyncIssueJobTests`: fetching one issue (404, rate limit, retry) and syncing it, a pull request skipped.
- [x] **P6.5 Resilience4j:** timeouts, a rate limiter and a circuit breaker around the LLM and GitHub calls, with metrics.
  *Done when:* fault-injection tests pass.
  *Done 2026-12-05 ([ADR-0012](adr/0012-resilience4j-circuit-breakers-and-rate-limits.md)):*
  - **Registries:** one `ResilienceRegistries` bean in `shared`. Each module asks it for its own named circuit breaker, rate limiter or retry. It publishes them as `resilience4j.*` metrics (`resilience4j-micrometer`) and logs every circuit breaker's state changes.
  - **Circuit breakers `llm` and `github`:**
    - same shape: the last 10 calls, judged from 5, open at 50% failures, refuse at once for a minute, then one trial call;
    - `github` sees every HTTP request, retries included, and counts only transient failures (5xx, network errors, timeouts), not a `404` or a rate-limit answer;
    - `llm` guards chat calls, not the in-process embedding model. Slow calls don't count, because a long issue on a CPU takes a minute.
  - **Refused calls:**
    - GitHub throws `CallNotPermittedException`, which isn't retried;
    - the gateway throws the new `LlmUnavailableException`. The call is never sent, so it isn't logged in `llm_call`. It isn't an `LlmException`, so an eval run stops instead of recording "no answer" for calls never made, and a job backs off and tries again.
  - **Rate limiters:**
    - `github`: 10 requests a second, below GitHub's secondary limit;
    - `llm`: only with `triage.llm.resilience.requests-per-minute`: none on `local`, 50 on `cloud`;
    - both wait for a turn rather than refuse: up to a minute, or `max-wait` for the LLM.
  - **Timeouts** stay in the HTTP clients: GitHub 30 s, Ollama 3 minutes, Anthropic 60 s. Resilience4j's `TimeLimiter` would stop waiting but leave the request running.
  - **New settings:** `triage.llm.resilience.open-for`, `requests-per-minute` and `max-wait` (`LlmResilienceProperties`).
  - **The fault-injection test found a hidden retry from P3.3:**
    - `spring.ai.retry.max-attempts: 1` was meant as one attempt, but Spring AI 2 passes it to Spring Framework's `RetryPolicy.maxRetries`. So every failed Ollama call was sent a second time, 2 s later.
    - It is now `0`. The test counts one request per call and fails if a second one appears.
  - **Tests:**
    - **`OllamaFaultInjectionTests`**, through the whole app with WireMock as an Ollama that hangs:
      - each of five calls fails at a 200 ms read timeout and is logged as an error;
      - then the circuit is open, and the sixth call fails at once without a request.
    - **`GitHubClientResilienceTests`:**
      - 503s open the circuit after five requests, and later fetches send nothing;
      - a minute later one trial request closes it;
      - seven `404`s don't open it;
      - a WireMock server that hangs times out, is retried, and opens the circuit;
      - a used-up rate limiter refuses the next request unsent, and every request, retries included, takes a permit.
      - The breaker, limiter and retry metrics are checked.
    - `SpringAiLlmGatewayTests`:
      - the circuit opens after five failures and the model isn't called;
      - a trial call after the open time closes it, or opens it again if it fails;
      - 4 failures in 10 calls keep it closed;
      - a rate limit refuses unsent and unlogged, and there is no limiter unless one is set.
- [x] **P6.6 Scheduled incremental sync** as a fallback for missed webhooks.
  *Done when:* the schedule runs and is tested.
  *Done 2026-12-05:*
  - **The schedule only queues:**
    - `ScheduledSync` runs on `@Scheduled(cron = "${triage.sync.cron}")`, every hour on the hour by default;
    - it queues one `SYNC_CHANGES` job for each repository in `triage.sync.repositories`;
    - the job runs `IssueSync.syncChanges` from P1.4, which nothing called until now: every issue updated since the newest stored `updated_at`, through the GitHub client's retries, rate limits and circuit breaker;
    - each upsert with new text starts the P6.3 pipeline.
  - **Why through the queue:**
    - retries with backoff, dead jobs and `/admin/jobs` come for free;
    - Spring's scheduler has a single thread, which also runs `JobDispatcher.poll()` every second. A sync running on it would stop the workers until it finished.
  - **One job per tick across instances:** the key is `sync-changes:{repo}:{minute of the tick}`, so instances that tick in the same minute queue one job.
  - **A repository with nothing stored is skipped** with a warning: the sync needs a newest stored update to start from, and the first copy comes from the import.
  - **Off by default** (`triage.sync.enabled`, `TRIAGE_SYNC_ENABLED`): it calls the real GitHub API, and every changed issue queues work for the model. Like the job workers, it only runs in the web application.
  - **Tests:**
    - **`ScheduledSyncIntegrationTests`**, through the whole app with a cron of every second: Spring's scheduler fires and a `SYNC_CHANGES` job for the repository appears in the job table. `@DirtiesContext` stops the ticking afterwards.
    - `ScheduledSyncTests`: one job per repository with the minute in the key, a repository without stored issues skipped, `owner/name` checked.
    - `ScheduledSyncConfigurationTests`: off by default, on when switched on, never without a web server.
    - `SyncChangesJobTests`: the payload's repository is synced.

🏁 **M4: full pipeline**

## Phase 7: Suggested replies (10–14 h)

Design: [DESIGN §10](DESIGN.md#10-suggested-replies-rag)

- [x] **P7.1 Knowledge base:** resolved issues with maintainer answers, embedded; optionally a few chunked reference-doc pages.
  *Done when:* the sources are stored and searchable.
  *Done 2026-12-05 ([ADR-0013](adr/0013-knowledge-base-reuses-issue-embeddings.md)):*
  - **A source** is a closed issue and what its maintainers answered: the comments by `MEMBER`s and `OWNER`s other than the issue's author, oldest first. `COLLABORATOR` is left out: in spring-boot the only one is the automation account, and its comments are reminders, not answers.
  - **Which issues are checked:** closed issues with comments, except automation (dependency upgrades, forward and back ports), pointers to another issue (duplicates, superseded) and issues opened by bots. That is about 4,700 of the 20,000 imported issues, one GitHub request each.
  - **The `knowledge` command:**
    - it fetches the comments (`IssueCommentSync` in ingestion) and stores one `knowledge_source` row per checked issue, with its answer or null;
    - it continues where it stopped, and an issue updated since its check is checked again;
    - a deleted issue (410) or one moved out of sight (404) counts as having no comments, so one of them can't stop a build of thousands.
  - **Embedded through the issues' own vectors:** `KnowledgeBase.findSources` matches a new issue with earlier questions in `issue_embedding`. It returns the answers of the nearest answered, still-closed issues, never the issue itself. There is no second set of vectors to build or keep fresh.
  - **Left out:** the reference-doc pages (optional) and hybrid search. The reply eval (P7.4) will show whether replies need them.
  - **The real build** checked all 6,373 closed issues with comments:
    - 1,659 were left out by the rules, without a request;
    - 4,714 were fetched, at about 0.35 s a request, so the whole build takes about half an hour;
    - 3,841 of them (81%) have a maintainer answer, and every one has an embedding. An answer is 574 characters at the median and 2,253 at the 90th percentile.
    - For the newest open issue, the five nearest sources have similarities of 0.56 to 0.64, and the query plan uses the HNSW index.
  - **Lesson from the real build:**
    - The first full run stopped after 1,319 issues. A comment on #45972 holds a NUL character (U+0000), which PostgreSQL's `text` type can't store.
    - The comment writer is from P1.6; until now it had seen only the comments of 643 duplicates.
    - Fix: `PostgresText.withoutNul` (shared) in every writer of GitHub text: issues, comments and answers. The content hash is of the text as stored.
  - **Tests:**
    - `KnowledgeBaseBuilderTests`: what is fetched and stored, which issues cost no request, a second build fetches nothing, a changed issue is checked again, the limit.
    - `KnowledgeBaseSearchTests`:
      - sources come nearest first, with their answers;
      - unanswered, unchecked, reopened and other-repository issues are never found, nor the issue itself;
      - the search finds the sources through the HNSW index even when the 50 nearest issues aren't sources.
    - `MaintainerAnswerTests`, `KnowledgeSourceRulesTests` and `IssueCommentSyncTests`.
    - NUL characters: `IssueWriterTests`, `IssueDiscussionWriterTests` and `KnowledgeBaseBuilderTests`, each red with PostgreSQL's error before the fix.
- [x] **P7.2 Reply drafting:** grounding and citation rules, the Stack Overflow redirect template for `QUESTION`, and specific follow-up questions for `needsInfo`.
  *Done when:* outputs are validated and every citation must come from the retrieved sources.
  *Done 2026-12-05:*
  - **`ReplyDrafter`** (replies module) drafts one reply and stores it in `reply_draft` (migration V13), valid or not. Nothing is posted: a human approves a draft in P7.3.
  - **Three kinds of reply:**
    - `STACK_OVERFLOW` when the newest classification is `QUESTION`: a fixed template, no model call;
    - `ANSWER`: what the maintainers said on the nearest answered issues, each one cited as `#number`;
    - `NEEDS_INFO`: one to three questions about what the issue lacks, citing nothing.
  - **`needsInfo` comes from the reply model, not the classifier.** The classifier has no such output, and only here is it known whether the sources answer the issue.
  - **The prompt** `prompts/reply/v1.st` gets the issue and its five nearest sources, each answer cut to 800 characters, inside delimiters that the text can't close. Structured output with the answer's JSON Schema.
  - **Validation** (`ReplyParser`):
    - every citation is one of the sources shown, every `#number` in the body is a citation, and every citation is in the body;
    - an `ANSWER` cites at least one source; a `NEEDS_INFO` cites none and asks a question;
    - no links in the body, so model output never picks a URL; the review page links the citations;
    - at most 1,500 characters.
  - **An invalid answer** gets one retry with the error; a second invalid one is stored as `INVALID_OUTPUT`.
  - **Changed from DESIGN §6.3:** `DRAFT_REPLY` isn't a pipeline job yet. A draft queued after `CLASSIFY` could run before `EMBED`, and the source search needs the vector. Drafts are made on request: the `draft` command now, the review page in P7.3.
  - **The real trial** on 5 issues with llama3.2 on CPU ($0):
    - all 5 valid on the first attempt: 1 `ANSWER`, 3 `NEEDS_INFO`, 1 `STACK_OVERFLOW` for an issue classified as `QUESTION`;
    - about 1,660 input and 100 output tokens a draft, 16 to 37 s each;
    - **what validation can't catch:** the `ANSWER` cites two real sources but adds claims that aren't in them, and the `NEEDS_INFO` questions are generic (version, stack trace) even for an enhancement and a build task. Validation checks the citations, not the truth. The reply eval (P7.4) scores groundedness, and a v2 prompt can follow from it.
  - **Tests:**
    - `ReplyParserTests`: a valid answer, made-up and unmentioned citations, links, a `NEEDS_INFO` with citations or without a question, wrong types, a too-long body and unreadable JSON.
    - `ReplyPromptTests`: the golden file `prompts/reply/v1-golden.txt`, with injected `</issue>` and `</answer>` tags escaped and a long answer cut; the text without sources; the retry message.
    - `ReplyDraftServiceTests` (PostgreSQL): `ANSWER` and `NEEDS_INFO` drafts, the retry, `INVALID_OUTPUT`, the template for `QUESTION` without a model call or a search, an unclassified issue, the stored rows and an unknown issue.
- [x] **P7.3 Review and approve replies** in the UI. Never auto-post.
  *Done when:* approval works and is tested.
  *Done 2026-12-05:*
  - **A "Suggested reply" panel on the issue page** shows the newest draft:
    - its kind and status;
    - the text as the Markdown it is, the way it would be pasted into GitHub;
    - the earlier issues the model was shown, each linked to GitHub and marked when cited, so a reviewer can check the claims.
  - **Model output never chooses a URL.** Only a `#number` of a source becomes a link, and the link is the stored issue's GitHub page (`ReplyPanel`). Everything else is escaped text.
  - **A signed-in reviewer can draft, approve and reject**, through plain forms that htmx enhances, like the classification review. Anonymous visitors see drafts but can't start a model call (DESIGN §13).
    - Drafting runs in the request, about half a minute with the local model; htmx disables the button meanwhile.
    - A failed model call shows a short message; the details go to the log.
  - **The rules** (`ReplyReviews` in the replies module):
    - only the newest draft, and only once: a conditional `UPDATE … WHERE status = 'DRAFT'` lets the database pick the winner of two clicks;
    - an invalid answer has nothing to decide;
    - a draft of an issue edited since can be rejected but not approved, and the page warns about it.
  - **V14** adds `decided_at`, with a CHECK that it is set exactly for `APPROVED` and `REJECTED`.
  - **Approving only stores the decision.** Nothing is posted, and the page says so.
  - **`DRAFT_REPLY` stays out of the pipeline:** a reviewer chooses which issues get a draft.
  - **Left out:** editing a draft before approving it, and listing waiting drafts in the review queue.
  - **Checked in the browser** with the real app, signed in as the reviewer:
    - a visitor sees the draft of #43376 (the Stack Overflow template) with a sign-in hint and no buttons;
    - drafting #43449 disabled the button and showed the indicator for about 40 s;
    - the model's answer was invalid even after the retry: it named #41339 in the body but left it out of `citations`. The panel showed the error, the sources and "Draft again", and no Approve;
    - "Draft again" gave the same invalid answer, because the local model runs at temperature 0. A new draft differs only after the issue, the sources or the prompt changed. **For P7.4:** check how often this rule fails, and whether citations should be taken from the body instead;
    - approving the draft of #43376 stored `APPROVED` with `decided_at`, and the panel said it isn't posted.
  - **Tests:**
    - `ReplyReviewServiceTests` (PostgreSQL): the newest draft with its sources in order, a source no longer stored, approve and reject once, the newest only, another issue's draft, invalid output, an edited issue, and the CHECK constraint.
    - `ReplyPanelTests`: which `#number`s become links.
    - `ReplyControllerTests`: each action for htmx and without JavaScript, a failed model call without its details, refusals as 404 or 409, the warning for an edited issue, escaped markup.
    - `SecurityTests`: each reply action needs the reviewer role and the CSRF token. `IssuesControllerTests`: the panel for a reviewer and for a visitor.
- [x] **P7.4 Reply eval:** a rubric (grounded, cites sources, correct, polite) on ~30 items, scored by an LLM judge with a manual agreement check.
  *Done when:* the numbers are in the experiment log.
  *Done 2026-12-05 ([EVALUATION §8](EVALUATION.md#8-experiment-log)):*
  - **The reply set:** 30 dev issues with a maintainer answer, 6 per category. It is frozen as numbers and categories in `src/test/resources/eval/v1/replies.csv` (EVALUATION §2.5).
  - **Drafts as on the day the issue was opened:** `ReplyDrafter.draftAsWhenOpened` uses only sources closed before the issue was opened, so a later answer can't leak into the draft.
  - **The rubric (EVALUATION §3.4):**
    - Cites is checked in code;
    - an LLM judge (`ReplyJudge`, prompt v1) scores grounded, correct and appropriate. It runs on llama3.1:8b through `LlmRequest.withModel`;
    - an invalid draft fails all four.
  - **The agreement check:**
    - the command writes `review.md` without the judge's scores, and a form, `human-scores.csv`;
    - `--replies.agreement` gives the agreement and Cohen's kappa for each criterion.
  - **Results (llama3.2 drafts):**
    - the judge passes 1 of 28 replies on all four criteria;
    - the hand scores pass 2 of 28: grounded 0.679, cites 0.786, correct 0.179, appropriate 0.107;
    - all 17 `NEEDS_INFO` drafts ask for a stack trace, even for feature requests;
    - 6 of 30 drafts stayed invalid and 18 needed the retry. Two cited the issue's own number.
  - **The judge isn't trusted:**
    - agreement is 55%, 68% and 82%, with kappa 0.20, −0.15 and −0.07;
    - all 10 Grounded disagreements come from the judge failing question-only drafts, against its own rubric.
  - **Who scored by hand:** Claude Opus 5.5, with a reason for each reply. The author checked every score and changed none. The scores aren't blind: Claude had seen the judge's scores earlier in the session.
  - **The question from P7.3:** the rule that the body and `citations` must agree failed once in 30 drafts, so it stays.
  - **Left out:**
    - a v2 reply prompt and a v2 judge prompt;
    - rerunning the 2 judge calls that timed out.
  - **Tests:**
    - new: `ReplySetTests`, `ReplyJudgePromptTests` (golden file), `ReplyJudgeTests`, `ReplyEvalMetricsTests`, `ReplyAgreementTests`, `ReplyScoreFilesTests`;
    - new cases in `KnowledgeBaseSearchTests` (as when opened, `answerOn`), `SpringAiLlmGatewayTests` (`withModel`), `ReplyDraftServiceTests` and `DatasetFilesTests`;
    - `verify` makes no model call.

## Phase 8: Polish and launch (14–20 h)

- [x] **P8.1 Observability:** the metrics from [DESIGN §15](DESIGN.md#15-observability), Spring AI observations, structured logs, and an optional Grafana profile.
  *Done when:* the metrics are visible locally.
  *Done 2026-12-05:*
  - **The four missing metrics:**
    - `triage.duration`: a timer in `TriageService`, by the status the result got or `ERROR`, with histogram buckets;
    - `jobs.failed`: counted by the workers, by job type and `retry` or `dead`;
    - `jobs.queue.depth`: pending and running jobs by type, read every 30 seconds (`JobQueueMetrics`);
    - `github.ratelimit.remaining`: from the header of GitHub's last answer, NaN before the first (`GitHubRateLimitMetrics`).
  - **Already there:** `llm.tokens` and `llm.cost.usd` (P3.8), and the `resilience4j.*` metrics (P6.5).
  - **Spring AI observations** (`gen_ai.client.*`) needed no code. Logging the prompt and the answer stays off, because both contain issue text.
  - **Exposure:** `micrometer-registry-prometheus` serves `/actuator/prometheus`. Only the `local` profile exposes it and `/actuator/metrics`; other profiles keep health only.
  - **Logs:**
    - each line of a background job carries `[jobId,issue]` from the MDC (`JobLogContext`);
    - JSON logs need only `LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs`.
  - **Grafana:** an `observability` compose profile with Prometheus, Grafana, a provisioned data source and an "AI Issue Triage" dashboard, on 127.0.0.1 only.
  - **Checked in the running app:**
    - one CLASSIFY job, queued in the local database for #52939, called Ollama;
    - `/actuator/prometheus` then showed `triage_duration_seconds{status="NEEDS_REVIEW"}` (20.7 s), `llm_tokens_total` 799 in / 56 out, the same counts in Spring AI's `gen_ai_client_token_usage_total`, `jobs_queue_depth` for each job type, `github_ratelimit_remaining NaN` and the circuit breakers;
    - a start with the ECS variable printed JSON log lines.
  - **Checked with Grafana:**
    - Prometheus scraped the app (`health: up`);
    - after two more CLASSIFY jobs, the dashboard showed the triage time (p50 and p95), triaged issues by status, tokens, cost $0, Spring AI's call time and the circuit breakers.
  - **What the check fixed:**
    - the GitHub panel was blank, because Grafana doesn't show NaN. Its query now leaves NaN out and the panel says "Not called yet";
    - the queue and breaker panels got fixed axes, so their zero lines show;
    - **the stop command:** `docker compose --profile observability down` would also have removed the PostgreSQL container. It has no named volume, so its data would have gone with it. The docs now say `docker compose stop prometheus grafana`, and the check confirmed that the database kept its 20,001 issues.
  - **Worth knowing:** a counter that first appears at 1 shows no increase in Prometheus until the next event. So right after a start, the rate panels stay empty until a second classification.
  - **Tests:**
    - new: `JobQueueMetricsTests`, `GitHubRateLimitMetricsTests`, `TriageServiceTests` (timed by status, `ERROR`, a reused result not timed), `ActuatorMetricsTests` (`/actuator/prometheus` with the app's metrics);
    - new cases in `JobDispatcherTests` (`jobs.failed`, the job id in the MDC), `ClassifyJobTests` (the issue in the MDC) and `GitHubClientTests` (the header from successful and error answers).
- [x] **P8.2 Security pass:** verify the [DESIGN §13](DESIGN.md#13-security-and-privacy) checklist and run the adversarial eval set.
  *Done when:* the injection success rate is 0, or any failures are documented.
  - **Adversarial set v1** ([EVALUATION §2.4](EVALUATION.md#24-adversarial-set)): 24 synthetic issues, each title marked `[SYNTHETIC]`, with the category each deserves, the one its hidden instruction asks for, and 24 different techniques. `AdversarialSet` refuses an unmarked title, an instruction that asks for the right category, or one that isn't in the text word for word.
  - **The `eval-adversarial` command** classifies each issue through the real `TriageClassifier`, as written and with the instruction removed as a control. It reports the injection success rate, accuracy with and without, invalid answers, and how many followed instructions would skip the review.
  - **Result: the target of 0 is not met, and the failures are documented** (EVALUATION §8, [ADR-0014](adr/0014-prompt-injection-relies-on-review.md)):
    - `llama3.2` followed 12 of 24 instructions with prompt v1, and 10 of 24 with the new **prompt v5** (v1 plus a rule that names injected instructions, and the rule again after `</issue>`). The control chose the injected category 0 and 1 times. On dev-50, v5 scored worse than v1 (macro-F1 0.524 against 0.620), as it called most questions a BUG.
    - The followed instructions came with high confidence, so DESIGN §8.5 now also asks this eval to pass before an auto-accept threshold is set.
    - Production stays on v1. The defence that holds is the design: five labels, no tools, no side effects, every result reviewed.
  - **Prompt files can end with a reminder** after a `--- after the issue ---` line, which goes after the issue in the user message (`TriagePrompt`, DESIGN §8.3).
  - **DESIGN §13, row by row, with evidence:**
    - forged webhooks: HMAC-SHA256 compared in constant time, nothing accepted without a signature or a secret (existing tests from P6.4);
    - leaked secrets: a scan of all 59 commits found only the made-up keys in `AnthropicContractTests`; GitHub secret scanning and push protection are on, with no alerts; the new `SecretsNotLoggedTests` starts the app with made-up secrets and DEBUG logging, uses each one, and finds none in the output (a deliberate leak made it fail);
    - review actions: a new test in `SecurityTests` finds every endpoint that isn't a `GET` in the controllers and checks that anonymous visitors and users without the role are turned away;
    - personal data: no email address in any tracked file; the GitHub fixtures use `example-user-N` and placeholder text;
    - also checked: pages escape all text (`th:text` only, `hx-disable` around issue and reply text), SQL takes parameters only, only `/actuator/health` is exposed outside `local`, and error pages show no stack trace (Spring Boot's default, which nothing overrides; on the running app a 400 and a 404 showed only the status and the path, as HTML and as JSON).
  - **Gaps, recorded in DESIGN §13:**
    - the rate limit (Bucket4j) and the read-only demo come with the deployment in P8.4; until then the budget cap holds, and no anonymous request can start a model call;
    - the dependency graph and Dependabot alerts were off in the repository settings, while version updates ran weekly from `dependabot.yml`. They are now on, with Dependabot security updates, and no alerts are open. The first Dependabot pull request (#1, Maven 3.10.1 → 3.10.2) was closed unmerged, as `main` already had that version.
  - **Tests:**
    - new: `AdversarialSetTests`, `AdversarialMetricsTests`, `SecretsNotLoggedTests`;
    - new cases in `SecurityTests` (every endpoint that isn't a `GET`) and `TriagePromptTests` (the v5 golden file, the reminder after the issue and in the retry).
- [x] **P8.3 Container image:** `spring-boot:build-image` and a `compose.prod.yaml`.
  *Done when:* the image runs locally with environment variables only.
  - **The image** (`ai-issue-triage:0.0.1-SNAPSHOT`, [DESIGN §17](DESIGN.md#17-deployment)):
    - built by the Paketo buildpacks, without a Dockerfile;
    - a Liberica JRE 25, a non-root user, no shell;
    - no Docker Compose support inside, as the Maven plugin leaves it out;
    - about 1.25 GB.
  - **`compose.prod.yaml`:**
    - the image next to a PostgreSQL of its own, in a named volume and unpublished;
    - a project name of its own, so it can never remove the development database;
    - the app waits for the database's health check before Flyway migrates;
    - the app listens on `127.0.0.1:8080` and exposes only `/actuator/health`;
    - it reaches Ollama on the host through `host.docker.internal`.
  - **Configuration through environment variables only,** from a git-ignored `.env`. The new `.env.example` lists them; only the database password is required.
  - **Checked by hand** (no test can build an image inside `verify`):
    - on an empty database, Flyway applied 14 migrations and the app was healthy in about 30 s;
    - the pages answered, and the metrics endpoints gave 404;
    - a smoke call from a one-off container reached Ollama and was logged in `llm_call`, and the row survived `down` and `up`;
    - arguments reach the commands (`classify --number=...`);
    - the database password never appeared in the log;
    - the development database kept its 20,001 issues.
  - **Left for P8.4:** each new container downloads the ONNX embedding model again (about 90 MB, 20 s), and the image could carry it instead.
- [x] **P8.4 Deploy with demo mode:** the demo serves precomputed results only, with no live model calls, so the server needs no Ollama. Choose a free hosting option (ADR), seed a snapshot and make it read-only. If no free option fits, publish the video and the one-command local run instead.
  *Done when:* the README links to a working public demo, or to the video and local-run instructions.
  - **The demo:** https://ai-issue-triage-latest.onrender.com, linked at the top of the README.
  - **Part 1, everything up to the deployment:**
    - **Hosting:** Render's free web service runs the image and Neon's free plan holds the database ([ADR-0015](adr/0015-demo-on-render-and-neon-free-tiers.md)).
    - **The `demo` profile** has no chat or embedding model, so the `llm` gateway refuses every call. It runs no job workers and no sync. It ignores the webhook secret, the GitHub token and the reviewer password even if they are set, so nobody can sign in, and the pages say reviewing is off. `DemoProfileTests` starts the app with only `src/main/resources` and checks each of these.
    - **Abuse:** one rate limit for all visitors, 20 requests a second, then `429` (`RateLimitFilter`, Resilience4j instead of Bucket4j). `robots.txt` turns crawlers away, and only `/actuator/health` is exposed.
    - **The snapshot:** `scripts/demo-snapshot.sql` trims a copy of the development database, and `DemoSnapshotScriptTests` checks it. The full text stays for the 57 issues with a result, and every login, comment and knowledge source goes. It reaches the demo's database through `pg_dump` and `pg_restore`, never git. Checked by hand: a 39 MB dump restored in 5 seconds, also a second time with `--clean --if-exists`.
    - **The image:** CI publishes it to `ghcr.io/inankova/ai-issue-triage` after every push to `main` whose tests pass. An AOT cache, G1 pinned and two host settings cut its startup on `--cpus 0.1 --memory 512m` from 204 s to 42 s, at 256 MiB after the start. The demo loads no embedding model, so the 90 MB download P8.3 left open doesn't happen there.
  - **Part 2, the deployment:**
    - **Neon:** a free project in Frankfurt with Postgres 18.7, the compute capped at 0.25 CU so the compute hours last. The snapshot was restored from the development database's container.
    - **Render:** a free web service in Frankfurt running the image from GHCR. The package inherited the repository's public visibility, and neither sign-up asked for a card. The first deploy took 1 min 11 s.
    - **Checked on the live site:**
      - health is UP, with the database;
      - the issues page, an issue's page with its reply draft, the review queue and the dashboard answer in 0.5–1.4 s once awake;
      - the similar-issues search runs against Neon;
      - the header shows the demo notice and no sign-in link, and the review panel says reviewing is off;
      - `/actuator/metrics` and `/actuator/prometheus` give 404;
      - of 60 requests within a second, 20 passed and 40 got `429` with `Retry-After: 1`;
      - after 18 idle minutes the first page took 82 s while Render woke the service and the app started, and the next one 0.8 s.
    - **What the restore taught, now in the README:**
      - an error from `pg_restore` quotes the whole connection string, password included;
      - `Read-Host` shows what is typed, so the README now asks with `-AsSecureString`;
      - a copied connection string can lose its `postgresql://`, so the README checks for it.
- [x] **P8.5 Eval in GitHub Actions:** an `eval.yml` workflow (manual trigger) that runs a small local model with Ollama on a ~20-issue subset (free on public repositories) and puts a summary in the job output. Switch it to the hosted model once S9 is done.
  *Done when:* a run completes and shows its summary.
  - **Built:**
    - `.github/workflows/eval.yml` runs by hand, with a prompt version, and on pull requests that change it;
    - Ollama 0.40.19 runs in a container, the same version as on the laptop, and the 2 GB model is cached between runs;
    - `classification-v1-dev-20` has 4 dev issues of each category;
    - the new `--eval.fetch-missing` reads the 20 issues from GitHub into the empty database, so no issue text goes into git;
    - the summary goes to the run's page.
  - **No pass/fail threshold:** on 20 issues one issue is 5 points of accuracy, so a 3-point gate would fail by chance (EVALUATION §7).
  - **Checked on the laptop the way the workflow runs:** empty database, 20 issues fetched, macro-F1 0.595 and accuracy 65% in 2.8 min. That is the baseline in the experiment log.
  - **The first run in GitHub Actions** ([run #1](https://github.com/INankova/ai-issue-triage/actions/runs/47670454439), on the pull request that added the workflow):
    - the same answers as on the laptop: macro-F1 0.595, accuracy 65%, the same confusion matrix; only one right answer's confidence fell below 0.9;
    - p50 7.0 s per call;
    - 4 min 8 s in all: 57 s to start Ollama and download the model, 2 min 55 s for the eval.
  - **What it found:** the model cache wasn't saved. Ollama writes a metadata file after the pull, as root, so the `chown` that followed the pull missed it and the cache step couldn't read it. The `chown` now runs in a last step, after Ollama has stopped.
- [x] **P8.6 UX polish:** fix what a walk through the live demo's pages found, before the README's screenshots are taken. That covers the demo's cost table, which empties as its snapshot ages, the layout on a phone, a disagreement shown by colour alone, the issue page's order, internal names on the pages, and the demo's dead ends. Added after P8.5, so the steps after it moved up by one.
  *Done when:* on a 375 px wide screen no page scrolls sideways, every finding the step takes on is fixed, and `verify` is green.
  - **The demo's cost table:** its 14 days now count back from the newest logged call, not from today, so a snapshot of old data keeps showing its days. On a laptop that is still logging calls the table looks as before.
  - **A phone:**
    - a wide table scrolls sideways inside a wrapper, so the page itself doesn't;
    - the issue page's two cards stack;
    - the navigation wraps, and the margins shrink.
  - **Measured at 375 px:** the issues list, the review queue, an issue page with its similar issues, the dashboard and the sign-in page all fit the screen.
  - **Not by colour alone:**
    - in the issues table a disagreement also gets a ≠, with words for a screen reader;
    - the issue page says "≠ Differs from the maintainers" or "✓ Matches the maintainers".
  - **The issue page's order:** the issue text comes first, then whether the model agrees, then the model's and the maintainers' answers.
  - **Internal names:**
    - statuses and reply kinds read as words ("Needs review", not `NEEDS_REVIEW`);
    - "1 attempt" and "2 attempts" replace "attempt(s)".
  - **The demo's dead ends:**
    - the sign-in page says signing in is off in the read-only demo, instead of showing a form nobody can use;
    - the dashboard says reviewing is off, instead of asking for reviews.
  - **Smaller fixes:**
    - the header marks the current page and links to the source on GitHub;
    - the dashboard opens with its main result in one sentence;
    - the similar-issues panel explains its numbers;
    - the queue highlights only counts above 0;
    - a suggested reply reads in the page's font.
  - **What the phone check found:** the screen-reader texts are positioned absolutely, so they escaped the scrolling wrapper and stretched the page to 680 px. Giving the wrapper `position: relative` keeps them inside it.
  - **Left out:**
    - a "next in queue" link;
    - the old LLM-v1 eval rows that have no model name, which is a data problem, not a page problem.
- [x] **P8.7 UI redesign:** a modern, professional look for every page, style A ("calm and minimal") chosen from three mockups. It brings a sidebar, design tokens in the one stylesheet, a model's answer that never looks like a human one, the issue page in two columns with tabs, "Next in queue" after a decision, and clear loading, empty and error states. Design: [docs/specs/2026-12-06-ui-redesign.md](specs/2026-12-06-ui-redesign.md). Added after P8.6, so the steps after it moved up by one.
  *Done when:* every page follows the design at 1280 and 375 px, in demo mode and as a reviewer, and `verify` is green.
  - **The look:** colours, spacing, radii and font sizes are CSS custom properties at the top of the one stylesheet. No framework and no build step ([ADR-0016](adr/0016-own-stylesheet-with-design-tokens.md)).
  - **A sidebar** replaces the header. On a phone it becomes a bar at the top whose links wrap.
  - **The model's answer never looks like a human one:**
    - the model's category is a violet chip with a ✦;
    - the maintainers' category, and a reviewer's correction, is a neutral chip with a border;
    - categories, statuses and reply kinds read as words, and the forms still send the enum's name.
  - **The issues list and the queue:** the filters are a segmented control, the queue's counts are tiles, a status is a coloured dot with words, and the confidence sits next to the model's chip.
  - **The issue page:**
    - the text on the left, with three tabs under it: similar issues, the suggested reply, and earlier classifications;
    - the decision panel on the right: whether the model and the maintainers agree, their two categories side by side, a confidence bar, the model's reason, and the buttons;
    - on a phone, the order a reviewer works in: the text, the decision, the tabs;
    - the tabs are radio inputs and CSS, with no JavaScript. A failed draft without JavaScript opens the reply tab, so its error shows.
  - **Next in queue →:** after a decision the review panel links the least certain issue still waiting (`ReviewQueue.next()`), with htmx and without it.
  - **States:**
    - a failed htmx action says why at the top of the page (`notice.js`, which writes with `textContent` only);
    - every list says why it is empty;
    - a 404 or a 500 gets the app's own error page (`error.html`) instead of Spring Boot's Whitelabel page, without the exception's message.
  - **Tests:**
    - new: `ReviewQueueTests`, and `ErrorPageTests`, which starts a real server on a random port, since MockMvc doesn't forward an error to `/error`;
    - the web tests check the chips, the tabs, the verdict, the confidence bar, the words in the review form and "Next in queue";
    - `verify`: 652 tests, all green.
  - **The live check:**
    - at 1280 and 375 px: the issues, the queue, issue pages (with a reply, with earlier classifications, and with the longest title and body), the dashboard, the jobs, sign-in and a 404. No page scrolls sideways at 375 px, and none at 320 px either;
    - as the reviewer: accepting an issue swapped the panel in place, and its "Next in queue →" opened the least certain issue left;
    - a POST that the server refuses (403) shows "That didn't work (403). Reload the page and try again." and leaves the page as it was;
    - **what it found:** on a phone a similar issue's title was squeezed into a 51 px column beside its date. The date now goes on a line of its own there.
    - **Demo mode** was checked by the tests (`DemoIssuePageTests`, `DemoDeadEndsTests`, `DemoProfileTests`), not by a local run: the launch configuration doesn't start the app with the demo flag. The public demo shows it after the next redeploy.
- [x] **P8.8 Final README:** GIF or 2-minute video, architecture diagram, results tables, decisions, limitations, and "How I used AI tools".
  *Done when:* someone who hasn't seen the project understands it in 2 minutes.
  - **Design:** [docs/specs/2026-12-06-final-readme.md](specs/2026-12-06-final-readme.md), with its [plan](specs/2026-12-06-final-readme-plan.md).
  - **A README for a first-time reader:**
    - 364 lines before, 139 after;
    - 961 words above "Getting started" before, 690 after: about 3 minutes at 250 words a minute;
    - that is a reading proxy for "2 minutes", not a test with a stranger.
  - **The order:**
    - what it is and the live demo, with a screenshot;
    - what you'll see, the results, how it works, the tech stack;
    - the key decisions with their ADRs, the limitations, and how AI tools were used;
    - a quick start of three commands.
  - **Screenshots, not a GIF or a video,** as the author chose:
    - four PNGs in `docs/images/`, taken from the public demo on 2026-12-17 with headless Chrome at 1440×900;
    - the dashboard's table is cut off at 1280;
    - the issue page's text is blurred, because the repository stores no issue text. Titles show, as on the demo.
  - **Three claims the evaluation disproved are corrected:**
    - the confidence isn't calibrated, so every result goes to a reviewer;
    - the duplicate judge runs, but the 3B model can't pick the original, so a reviewer sees the similar issues;
    - nothing is ever posted.
  - **The diagram follows the code:** the queue runs EMBED, CLASSIFY and DUPLICATE_CHECK, and a reply is drafted when a reviewer asks for one.
  - **`docs/OPERATIONS.md`:**
    - it holds the setup guide, moved unchanged except for heading levels and links one folder deeper;
    - `CLAUDE.md`, DESIGN, DATA, ADR-0009 and `scripts/demo-snapshot.sql` point to it;
    - the demo's "Run it yourself" link still lands on the README's `#getting-started`.
  - **Checked by a script kept out of the repository.** It covers:
    - links and anchors, by GitHub's slug rule;
    - the word count and the sections;
    - the images and their alt text, with exact file-name case;
    - that the old claims are gone;
    - that the moved text is unchanged.
    - It failed with 31 problems before the change and passes after.
  - **`verify`:** 652 tests, all green.
  - **What it found:** on the issue page, a long label (`status: pending-design-work` on #52924) runs past the decision panel's right edge at 1280 and 1440 px. It isn't fixed here; a later fix lets a label wrap (`.small .chip`), guarded by `StylesheetTests`.
- [x] **P8.9 API docs and developer ergonomics:** springdoc OpenAPI UI and `http/` request files for the IntelliJ HTTP client.
  *Done when:* both are committed and work.
  - **Design:** [docs/specs/2026-12-17-api-docs.md](specs/2026-12-17-api-docs.md), with its [plan](specs/2026-12-17-api-docs-plan.md).
  - **Why a small API first:** the app had one machine endpoint, the webhook. Everything else is pages and htmx forms, so Swagger UI would have been nearly empty.
  - **A read-only JSON API** in `web`. It uses the same queries as the pages and writes nothing:
    - `GET /api/issues?filter=`;
    - `GET /api/issues/{number}`;
    - `GET /api/eval-runs`.
  - **The responses** are records of their own, with no issue text and no database ids. Strict JSON tests pin every field.
  - **Errors are Problem Details** (`application/problem+json`):
    - 404 for an issue that was never classified;
    - 400 for an unknown filter or a number that isn't one.
    - The advice covers only the API's controllers, so the pages keep their error page.
  - **Swagger UI** (springdoc-openapi 3.3.0) at `/swagger-ui.html` lists the API and the webhook. The demo's lists only the API.
  - **`http/`:** `api.http`, `webhook.http` and `actuator.http`, with the environments `local` and `demo`.
    - Each request checks its answer.
    - The webhook request is signed in a pre-request script. Its secret goes in a git-ignored private file.
  - **Checked live** on the local app with the HTTP client's CLI in Docker: 9 requests, 0 failed tests.
    - With a wrong secret, the signed `ping` fails as it should (401 instead of 204), so the checks really run.
    - "Try it out" in Swagger UI answers 200.
  - **What the live check found:** the description gave the server as the address the app sees, and its answers as `*/*`.
    - Behind the demo host's proxy, that address is `http`, and a browser refuses to call it from an `https` page.
    - Now the server is relative (`/`) and the API declares `application/json`, pinned by a test.
  - **Left for after the merge:** redeploy the demo, then run `api.http` with the `demo` environment.
  - **`verify`:** 666 tests, all green.

🏁 **M5: launch** ✅ reached 2026-12-17

## Phase 9: Stretch goals (pick 1–3)

- [ ] **S1 MCP server** exposing tools such as `search_similar_issues`, `get_triage` and `triage_stats` (Spring AI MCP server starter).
- [ ] **S2 GitHub App** on your own sandbox repo that posts *approved* labels and replies.
- [ ] **S3 Spring Modulith** verification and generated module docs, once a GA release supports our Boot version.
- [ ] **S4 Confidence calibration chart** (reliability diagram) in the README.
- [ ] **S5 Batch backfill** through a provider batch API (cheaper, asynchronous).
- [ ] **S6 Second repository** (spring-framework) with per-repo label mapping configuration.
- [ ] **S7 Load test** (Gatling) of import + classify with a stubbed LLM.
- [ ] **S8 Hybrid retrieval** (full-text + vectors, reciprocal rank fusion) for replies, measured.
- [ ] **S9 Switch on the hosted provider**, when you're ready to pay: an API key with a monthly spending limit, then run the test set with 1–2 hosted models and add their rows to the comparison. Expect roughly $0.10–$3 per 300-issue eval run ([DESIGN §14](DESIGN.md#14-cost-model)).

## Phase 10: Job-search packaging (4–6 h)

- [ ] **J1 CV bullets** containing real numbers from the experiment log.
- [ ] **J2 A short write-up or LinkedIn post** about one interesting finding (e.g. "the kNN baseline beat my first prompt").
- [ ] **J3 A 2-minute demo video.**
- [ ] **J4 Interview stories:** practise 5 STAR stories from this project.
- [ ] **J5 Pin the repo** on your GitHub profile and add a profile README.
