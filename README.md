# AI Issue Triage

[![CI](https://github.com/INankova/ai-issue-triage/actions/workflows/ci.yml/badge.svg)](https://github.com/INankova/ai-issue-triage/actions/workflows/ci.yml)

A Spring Boot service that triages GitHub issues for a large open-source project. It classifies issues, finds likely duplicates and drafts replies, and it routes every suggestion through a human review queue. Its accuracy is **measured** against labels the project's maintainers applied.

**Live demo: [ai-issue-triage-latest.onrender.com](https://ai-issue-triage-latest.onrender.com/issues)**. It is read-only and shows results the local model computed earlier, with no model behind it. It runs on a free server that sleeps when nobody visits, so the first page after a quiet spell takes about a minute and a half; later pages answer in about a second. To run everything yourself, see [Getting started](#getting-started).

> 🚧 **Status: the full pipeline runs (milestone M4).** Phases 0–7 are done: foundations, data ingestion, eval datasets and baselines, LLM classification, the review UI, embeddings with duplicate search, background jobs with webhooks, and suggested replies.
> - An issues page shows each prediction next to the maintainers' label, and a signed-in reviewer can accept or correct it.
> - A review queue lists what still needs a human, least certain first.
> - A dashboard shows the eval results, the agreement from reviews and the model calls per day.
> - Reviewed labels can be exported as feedback data, never mixed into a test set.
> - All 20,000 issues are embedded in process, and an issue's page shows its most similar earlier issues. The retrieval, the duplicate judge, a kNN baseline and few-shot prompting are all measured.
>
> - Background jobs carry a new or edited issue from the upsert to its embedding, classification and duplicate check, and a signed GitHub webhook starts the same pipeline.
> - Circuit breakers and rate limiters guard the model and GitHub calls, proven with fault-injection tests against a hung Ollama and a failing GitHub.
> - An optional hourly sync catches up with changes whose webhook delivery never arrived.
>
> - A knowledge base for suggested replies stores what the maintainers answered on 3,841 closed issues, searchable with the same embeddings.
> - Reply drafts cite only the earlier issues the model was shown, or ask what is missing; a question gets a Stack Overflow redirect. Every draft is validated, and a reviewer drafts, approves or rejects it on the issue page. Nothing is ever posted.
> - The replies are measured on 30 answered issues with a rubric, scored by an LLM judge and checked against hand scores.
>
> - Metrics for Prometheus, an optional Grafana dashboard, and log lines that name their job and issue.
> - A security pass with evidence for each threat. 24 synthetic issues with hidden instructions show that the local 3B model follows about half of them, with high confidence. So the model can only suggest one of five labels, changes nothing by itself, and every result waits for a reviewer.
>
> - A public, read-only demo on free hosting, which calls no model and changes no data.
>
> Phase 8 (polish and launch) is under way. Progress is tracked in [docs/ROADMAP.md](docs/ROADMAP.md).

## What it does

- **Imports** issues from [spring-projects/spring-boot](https://github.com/spring-projects/spring-boot) through the GitHub REST API, handling pagination, rate limits and incremental sync; webhooks pick up new issues.
- **Classifies** each issue as bug, enhancement, documentation, question or invalid. The LLM's structured output is mapped to a Java record, validated, retried when invalid, and routed by calibrated confidence.
- **Finds duplicates** in two stages: a vector search in PostgreSQL/pgvector, then an LLM judge over the top candidates.
- **Drafts replies** grounded in similar resolved issues, with links to the sources. Nothing is posted without approval.
- **Measures itself:** a separate evaluation harness reports precision, recall, cost and latency for every prompt and model version, compared against simple baselines.

## Why

Maintainers of popular projects spend hours sorting incoming issues. Spring Boot's maintainers have already labelled thousands of issues: about 4,800 bugs, 4,300 enhancements, 3,100 documentation issues and 2,000 duplicates. Those labels are real ground truth, so this project can report honest accuracy numbers instead of demos that only *look* convincing.

## How it works

```mermaid
flowchart LR
    GH[(GitHub API<br/>+ webhooks)] --> ING[Ingestion]
    ING --> DB[(PostgreSQL<br/>+ pgvector)]
    ING --> Q[[Job queue]]
    Q --> EMB[Embed]
    Q --> CLS[Classify<br/>structured output<br/>+ validation]
    Q --> DUP[Duplicate check<br/>vector search + LLM judge]
    Q --> REP[Draft reply<br/>RAG with citations]
    CLS --> RQ[Human review queue]
    DUP --> RQ
    REP --> RQ
    RQ -->|corrections| DB
```

Details: [docs/DESIGN.md](docs/DESIGN.md)

## Results

*Filled in from the [experiment log](docs/EVALUATION.md#8-experiment-log) as each phase lands. No number here is made up.*

| Classifier | Model | Macro-F1 (test, n=300) | Coverage @ 95% precision | $ / 1k issues | p50 latency |
|---|---|---|---|---|---|
| Majority-class baseline | n/a | 0.057 | 0% | $0 | n/a |
| Keyword baseline | n/a | 0.302 | 0% | $0 | n/a |
| kNN over embeddings (7 nearest train issues vote) | all-MiniLM-L6-v2, in process | 0.303 | 0% | $0 | n/a |
| LLM, prompt v1, free-text JSON | llama3.2 3B, local CPU | 0.472 | 0% | $0 | 5.4 s |
| LLM, final: prompt v1 + structured output | llama3.2 3B, local CPU | **0.502** | 0% | $0 | 5.4 s |

How these numbers are produced: [docs/EVALUATION.md](docs/EVALUATION.md). A GitHub Actions workflow, [Eval](.github/workflows/eval.yml), runs the same local model on 20 dev issues whenever it is started from the Actions tab, and shows the summary on the run's page.

What they say so far ([details](docs/EVALUATION.md#8-experiment-log)):
- A small local model beats the keyword rules clearly, at $0.
- Making the model follow a JSON Schema (structured output) did more than any prompt rewording: invalid answers went from 24% to 0%.
- The model can't yet tell a real bug from a user's own problem: INVALID is almost never predicted, and its confidence isn't calibrated. No threshold keeps 95% precision, so every result still goes to a human.
- Bigger isn't better on a laptop: on the dev split, `llama3.1:8b` scored no better than the 3B model (0.455 vs 0.519) at 2.7× the latency, and a 1B model was unusable ([ADR-0010](docs/adr/0010-default-local-model.md)).
- **The kNN baseline beats the LLM on one category: INVALID** (F1 0.315 against 0.039 on test). Overall the LLM is far ahead (0.502 against 0.303), and better on every other category.
- Showing the model similar earlier issues as examples (dynamic few-shot, prompt v4) made it worse on dev-50 (0.505 against 0.620) and three times slower, so the final prompt stays v1.
- Duplicate detection: the embedding search finds the original among the 10 nearest earlier issues for 66% of known duplicates. The 3B model can't judge which one it is, so a reviewer sees the "Similar earlier issues" panel instead ([EVALUATION](docs/EVALUATION.md#8-experiment-log), [ADR-0011](docs/adr/0011-embedding-model.md)).
- Suggested replies: only 2 of 28 drafts by the 3B model pass all four rubric criteria. Most are grounded, but they ask for a stack trace instead of answering, even for feature requests. The 8B judge agreed with the hand scores too little to be trusted, so the hand scores count ([EVALUATION](docs/EVALUATION.md#8-experiment-log)).

## Tech stack

| Area | Choice |
|---|---|
| Language and framework | Java 25, Spring Boot 4.2, Maven |
| Data | PostgreSQL 18 + pgvector, Flyway, Spring Data JPA, JdbcClient |
| AI | Spring AI 2.1: local models via Ollama by default (**runs at $0**), hosted Claude models implemented behind the `cloud` profile, in-process ONNX embeddings, structured output |
| Background work | Postgres-backed job queue (`FOR UPDATE SKIP LOCKED`), virtual threads, Resilience4j |
| UI | Thymeleaf + htmx (server-rendered) |
| Testing | JUnit, AssertJ, Mockito, Testcontainers, ArchUnit, plus a separate eval harness |
| Delivery | Docker Compose, GitHub Actions, Cloud Native Buildpacks |

The reason behind each choice is recorded in [docs/adr](docs/adr/).

## Getting started

```powershell
# Prerequisites: JDK 25, Docker Desktop, Ollama, a GitHub token in GITHUB_TOKEN
# No paid API key needed: the default profile uses free local models
.\mvnw.cmd verify            # build + tests (no real LLM or GitHub calls)
.\mvnw.cmd spring-boot:run   # starts PostgreSQL via Docker Compose automatically

# Import the 20,000 most recent Spring Boot issues, plus comments on the duplicates among them,
# into the local database (about 1,700 GitHub requests, ~15 min); this is the dataset docs/DATA.md describes
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=import" "-Dspring-boot.run.arguments=--limit=20000"

# Embed every stored issue with the local ONNX model ($0, about 7 minutes for 20,000; it continues where it stopped).
# The first run downloads the model (about 90 MB) and the PyTorch libraries it uses (about 72 MB), once.
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=embed"

# Build the knowledge base for suggested replies: what the maintainers answered on closed issues
# (about 4,700 GitHub requests, ~30 min; it continues where it stopped)
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=knowledge"

# Draft a suggested reply to stored issues with the local model and save it ($0; numbers separated by commas).
# Nothing is posted to GitHub: a draft waits for a human.
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local,draft" "-Dspring-boot.run.arguments=--number=52924"

# Eval the suggested replies: draft for 30 answered past issues and have a bigger local model judge them
# ($0, about an hour; nothing is stored or posted). The report includes a form for scoring the same replies by hand.
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=eval-replies,local" "-Dspring-boot.run.arguments=--replies.judge-model=llama3.1:8b"

# Rebuild the frozen evaluation datasets in src/test/resources/eval/v1 (issue numbers and labels only)
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=datasets"

# Check that the local model answers through the llm gateway (needs Ollama running with llama3.2)
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local,smoke"

# Classify stored issues with the local model and save the results in triage_result (comma-separated numbers)
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local,classify" "-Dspring-boot.run.arguments=--number=39034,39065"

# Then start the app and open http://localhost:8080/issues: predictions next to the maintainers' labels
.\mvnw.cmd spring-boot:run

# Evaluate a baseline (b0 or b1) on the dev split; the report goes to eval-output/
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=eval" "-Dspring-boot.run.arguments=--eval.dataset=classification-v1-dev --eval.classifier=b1"
```

### Signing in as a reviewer

Anyone can browse the issues, the review queue and the dashboard without an account. Accepting or correcting a classification needs the one reviewer account, which comes from two environment variables. Without a password there is no account, and the app is read-only.

```powershell
$env:TRIAGE_REVIEWER_USERNAME = "reviewer"   # optional; "reviewer" is the default
$env:TRIAGE_REVIEWER_PASSWORD = "<a password of your choice>"
.\mvnw.cmd spring-boot:run                   # then sign in at http://localhost:8080/login
```

The password is hashed with BCrypt at startup and never logged. Every review action also needs the CSRF token, which each form carries.

### Receiving GitHub webhooks (optional)

The app takes GitHub `issues` deliveries at `POST /webhooks/github`. It checks their signature, queues a job and answers `202` at once. The job reads the issue from GitHub again and stores it, which starts the pipeline if the text is new: embedding, classification and the duplicate check, with real Ollama calls. Without `TRIAGE_WEBHOOK_SECRET` every delivery is refused with `401`.

You can't add a webhook to spring-projects/spring-boot, so try it with a public sandbox repository of your own. [smee.io](https://smee.io/) forwards GitHub's deliveries to your machine:

1. Open [smee.io](https://smee.io/), choose **Start a new channel** and copy its URL.
2. Make a random secret:

   ```powershell
   $bytes = New-Object byte[] 32; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes); ($bytes | ForEach-Object { $_.ToString("x2") }) -join ""
   ```

3. In the sandbox repository, open **Settings → Webhooks → Add webhook**:
   - **Payload URL:** the smee.io channel URL;
   - **Content type:** `application/json` (form data is refused with `400`);
   - **Secret:** the secret from step 2;
   - **Which events:** *Let me select individual events*, then only **Issues**.
4. Forward the channel to the app (needs Node.js). `npx.cmd` rather than `npx`, because Windows PowerShell's default execution policy refuses to run the `npx.ps1` script:

   ```powershell
   npx.cmd smee-client --url https://smee.io/<your channel> --target http://localhost:8080/webhooks/github
   ```

5. Start the app with the same secret:

   ```powershell
   $env:TRIAGE_WEBHOOK_SECRET = "<the secret>"
   .\mvnw.cmd spring-boot:run
   ```

6. Open or edit an issue in the sandbox repository. **Recent Deliveries** on the webhook's page shows `202`. Signed in as the reviewer (see above), http://localhost:8080/admin/jobs shows the `SYNC_ISSUE` job, then `EMBED`, `CLASSIFY` and `DUPLICATE_CHECK`.

GitHub's first delivery, `ping`, is answered with `204`: the secret matches, but there is nothing to do. The secret is never logged.

### Syncing on a schedule (optional)

A webhook delivery can be missed, for example while the app or the smee.io client isn't running. With `TRIAGE_SYNC_ENABLED=true`, the app catches up every hour on the hour:

- it queues a `SYNC_CHANGES` job for each repository in `triage.sync.repositories` (by default spring-projects/spring-boot);
- the job fetches every issue updated since the newest one stored, and changed ones go through the pipeline.

```powershell
$env:TRIAGE_SYNC_ENABLED = "true"
.\mvnw.cmd spring-boot:run
```

It is off by default for two reasons:

- **It calls the real GitHub API.** Set `GITHUB_TOKEN` for 5,000 requests an hour instead of 60.
- **Every changed issue queues work for Ollama.** The first sync after a long break can find hundreds of them.

Each repository needs an import first; one without stored issues is skipped with a warning in the log. The schedule (`triage.sync.cron`) and the repositories are in `application.yml`.

### Metrics, logs and dashboards (optional)

While the app runs with the default `local` profile, its metrics are at:

- http://localhost:8080/actuator/metrics, to browse them;
- http://localhost:8080/actuator/prometheus, for Prometheus.

They include the time to triage an issue, the jobs waiting by type, failed job tries, LLM tokens and cost, the GitHub requests left this hour and the circuit breakers. Spring AI adds its own timings of each model call (`gen_ai.client.*`). The list is in [DESIGN §15](docs/DESIGN.md#15-observability).

For dashboards, start Prometheus and Grafana next to the app, then open http://localhost:3000:

```powershell
docker compose --profile observability up -d
```

The first start downloads the two images. Grafana opens the "AI Issue Triage" dashboard without a sign-in, and it is reachable from this machine only. Stop the two with `docker compose stop prometheus grafana`. Don't use `docker compose down` here: it also removes the PostgreSQL container, and its data with it.

Each log line of a background job starts with `[jobId,issue]`, such as `[42,spring-projects/spring-boot#43481]`. For JSON logs, with the same two values as fields:

```powershell
$env:LOGGING_STRUCTURED_FORMAT_CONSOLE = "ecs"
.\mvnw.cmd spring-boot:run
```

### Switching on a hosted model (optional, costs money)

Everything above runs at $0 on Ollama. A hosted model from Anthropic is implemented behind the `cloud` profile and stays off until you add a key ([ADR-0009](docs/adr/0009-free-by-default-local-models.md)). It goes through the same `llm` gateway, so every call is still logged with its tokens and cost, and the daily budget cap applies.

1. Create a Developer API key in the [Claude Console](https://platform.claude.com) and put it in the environment of the shell you run from. Never commit it.

   ```powershell
   $env:ANTHROPIC_API_KEY = "<your key>"
   ```

2. Use `cloud` where the commands above use `local`:

   ```powershell
   .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=cloud,smoke"
   .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=eval,cloud" "-Dspring-boot.run.arguments=--eval.dataset=classification-v1-dev-50 --eval.classifier=llm"
   ```

Things to know before you do:

- **Model and price:** `claude-opus-5-5` at $4 / $20 per million input / output tokens, set in `application-cloud.yml`. A triage call is about 1,500 tokens in and 200 out, so roughly $0.01 per issue. `claude-haiku-5-5` ($0.10 / $0.50) is the cheap alternative: change the model and its two prices together.
- **Budget cap:** calls stop for the rest of the UTC day once they have cost $1.00 (`triage.llm.daily-budget-usd`). A full test run needs more, for example `--triage.llm.daily-budget-usd=5`.
- **What is tested:** contract tests run the whole path against a WireMock stand-in for the Anthropic API, with a made-up key and no network. They cover the request format and structured output, reading the answer and its token counts, and rate-limit (429) and overload (529) errors. No real call has been made yet. The official Java SDK sends the key as `Authorization: Bearer`, while Anthropic's cURL examples use `x-api-key`; the first real call will confirm the SDK's form works.

### Running in Docker (optional)

The app also runs as a container image, next to a database of its own, configured with environment variables only. Ollama stays on your machine.

1. Build the image with Cloud Native Buildpacks; no Dockerfile is needed. The first build downloads the buildpack builder, about 1 GB.

   ```powershell
   .\mvnw.cmd spring-boot:build-image
   ```

2. Copy `.env.example` to `.env` and set at least `TRIAGE_DB_PASSWORD` to a long random string. Git ignores `.env`.
3. Start it, then open http://localhost:8080:

   ```powershell
   docker compose -f compose.prod.yaml up -d
   ```

Things to know:

- **The database starts empty** and lives in the `ai-issue-triage-prod_triage-db` volume, apart from the development database. The commands run against it in a one-off container, with the profile as an environment variable and the arguments after the service name. For example, to import 100 issues (real GitHub calls): `docker compose -f compose.prod.yaml run --rm -e SPRING_PROFILES_ACTIVE=import app --limit=100`.
- **The password is fixed when the volume is created.** Changing `TRIAGE_DB_PASSWORD` later locks the app out of its own database; delete the volume first (`down -v`), which deletes the data.
- **Stop it with `docker compose -f compose.prod.yaml down`.** That keeps the data; `down -v` deletes it. The file has its own project name, so this never touches the development database.
- **Only http://localhost:8080 reaches it,** and only `/actuator/health` is exposed. Without `TRIAGE_REVIEWER_PASSWORD` it is read-only.
- **Each new container downloads the embedding model** (about 90 MB) on its first start, which adds about 20 seconds.

### Deploying the demo

The public demo runs the image that CI publishes, on Render's free tier, with a trimmed copy of the development database on Neon's free tier ([ADR-0015](docs/adr/0015-demo-on-render-and-neon-free-tiers.md)). The `demo` profile calls no model and changes nothing. It has no models, no job workers and no sync, and nobody can sign in. The webhook secret, the GitHub token and the reviewer password are ignored even if they are set.

1. **Make the snapshot.** Stop the app first: Postgres copies a database only while nobody is connected to it. Copy the development database, trim the copy with [scripts/demo-snapshot.sql](scripts/demo-snapshot.sql), and dump it. The script keeps the full text only of issues with a result, and drops every login, comment and knowledge source.

   ```powershell
   docker compose exec -T postgres psql -U triage -d postgres -c "CREATE DATABASE triage_demo TEMPLATE triage"
   ```

   ```powershell
   docker compose cp scripts/demo-snapshot.sql postgres:/tmp/demo-snapshot.sql
   ```

   ```powershell
   docker compose exec -T postgres psql --single-transaction -v ON_ERROR_STOP=1 -U triage -d triage_demo -f /tmp/demo-snapshot.sql
   ```

   ```powershell
   docker compose exec -T postgres pg_dump -U triage -d triage_demo --format=custom --no-owner --no-privileges -f /tmp/triage-demo.dump
   ```

2. **Create the database** in a free Neon project, with Postgres 18 like the development database, in the region where the app will run (the demo uses Frankfurt for both). Copy its connection string for a direct connection, not the pooled one (whose host name contains `-pooler`). Lowering the compute's maximum size from 2 to 0.25 CU (Computes, Edit) makes the 100 free compute hours last: they count size times time.
3. **Restore the snapshot into it, from the project folder.** Do this before the app's first start: on an empty database Flyway would create the schema, and the restore would then collide with it.
   - The first command asks for the connection string without showing it. The second turns it back into plain text for this one PowerShell session.
   - `-e DEMO_DATABASE_URL` hands it to the container without putting it on a command line.
   - The schema arrives with Flyway's history, so the app runs no migration on its first start.
   - For a later snapshot, add `--clean --if-exists` after `pg_restore` to replace what is there.

   ```powershell
   $secure = Read-Host "Neon connection string" -AsSecureString
   ```

   ```powershell
   $env:DEMO_DATABASE_URL = [System.Net.NetworkCredential]::new("", $secure).Password
   ```

   The next check must print `True`. If it prints `False`, the copy left out the beginning: add it with `$env:DEMO_DATABASE_URL = "postgresql://" + $env:DEMO_DATABASE_URL`.

   ```powershell
   $env:DEMO_DATABASE_URL.StartsWith("postgresql://")
   ```

   ```powershell
   docker compose exec -T -e DEMO_DATABASE_URL postgres sh -c 'pg_restore --no-owner --no-privileges --dbname=$DEMO_DATABASE_URL /tmp/triage-demo.dump'
   ```

   - **Silence means success.** An error message from `pg_restore` can quote the whole connection string, password included: hide the password before sharing it.
   - Then clean up: `Remove-Item Env:DEMO_DATABASE_URL`, `docker compose exec -T postgres rm /tmp/triage-demo.dump /tmp/demo-snapshot.sql`, and `docker compose exec -T postgres psql -U triage -d postgres -c "DROP DATABASE triage_demo"`.
4. **Run the image on Render.** CI publishes `ghcr.io/inankova/ai-issue-triage:latest` after every push to `main` whose tests pass. The package inherits the repository's public visibility, so Render pulls it without credentials. Create a web service from that existing image, on the free instance type in the database's region. Set the health check path `/actuator/health` (under Advanced) and these environment variables:

   | Variable | Value |
   |---|---|
   | `SPRING_PROFILES_ACTIVE` | `demo` |
   | `SPRING_DATASOURCE_URL` | `jdbc:postgresql://<host>/<database>?sslmode=require`, with the host and database from the Neon connection string |
   | `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD` | From the same connection string |
   | `BPL_JVM_THREAD_COUNT` | `40`, so that the JVM fits in 512 MB |
   | `JAVA_TOOL_OPTIONS` | `-XX:ReservedCodeCacheSize=64M -XX:TieredStopAtLevel=1`: a smaller code cache, and only the quick compiler, which starts faster on a tenth of a CPU |

Things to know:

- **The first visit after 15 quiet minutes is slow,** while Render wakes the service and the app starts: 82 seconds, measured on the live demo. The next page took 0.8 seconds.
- **Render doesn't pull a newer `latest` by itself.** Redeploy the service after CI has published a new image.
- **Neon's free plan has 100 compute hours a month.** The demo closes idle database connections after a minute, so the database can sleep between visits. If the hours run out, the demo stops until the next month, and the data stays.

## Documentation

| Document | Contents |
|---|---|
| [DESIGN](docs/DESIGN.md) | Goals, architecture, data model, AI pipeline, security, cost |
| [ROADMAP](docs/ROADMAP.md) | Step-by-step plan with progress |
| [EVALUATION](docs/EVALUATION.md) | Datasets, metrics, baselines, experiment log |
| [DATA](docs/DATA.md) | What the imported issues look like: labels, exclusions, conflicts, text lengths, duplicates |
| [ADRs](docs/adr/) | Architecture decisions and their trade-offs |
| [RESOURCES](docs/RESOURCES.md) | Curated official documentation |

## How AI tools were used to build this

AI coding assistants help with this project (see [CLAUDE.md](CLAUDE.md) for the rules they follow). This section will describe what they did, what was reviewed or rewritten by hand, and why. Every line in this repository is code the author understands and can explain.

## Data and licence

Issue data comes from the public [spring-projects/spring-boot](https://github.com/spring-projects/spring-boot) repository through the GitHub API. The repository stores issue numbers and labels for evaluation, not issue text. Licence: [MIT](LICENSE).
