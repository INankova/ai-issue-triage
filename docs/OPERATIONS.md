# Operations

Everything needed to run, operate and deploy AI Issue Triage. The [README](../README.md) has the short version. Run the commands from the repository's root.

## Commands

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

## Signing in as a reviewer

Anyone can browse the issues, the review queue and the dashboard without an account. Accepting or correcting a classification needs the one reviewer account, which comes from two environment variables. Without a password there is no account, and the app is read-only.

```powershell
$env:TRIAGE_REVIEWER_USERNAME = "reviewer"   # optional; "reviewer" is the default
$env:TRIAGE_REVIEWER_PASSWORD = "<a password of your choice>"
.\mvnw.cmd spring-boot:run                   # then sign in at http://localhost:8080/login
```

The password is hashed with BCrypt at startup and never logged. Every review action also needs the CSRF token, which each form carries.

## The JSON API and the `http/` files

A read-only JSON API returns what the pages show. It writes nothing, needs no account, and returns no issue text: each issue links to GitHub instead.

| Request | Returns |
|---|---|
| `GET /api/issues?filter=all` | The newest classification of every classified issue, highest number first; `disagreements` or `needs-review` narrow it as on the issues page |
| `GET /api/issues/{number}` | One issue, with every classification it got and the review decision on the newest |
| `GET /api/eval-runs` | The newest run of each classifier and model on each dataset, as on the dashboard |

An error answers as a Problem Detail ([RFC 9457](https://www.rfc-editor.org/rfc/rfc9457), `application/problem+json`): 404 for an issue that was never classified, 400 for an unknown filter or a number that isn't one.

- **Swagger UI:** http://localhost:8080/swagger-ui.html while the app runs, with the OpenAPI description at `/v3/api-docs`. It lists the API and the webhook. The demo's lists only the API: https://ai-issue-triage-latest.onrender.com/swagger-ui.html.
- **The `http/` files** are requests for the IntelliJ HTTP client, and each one checks its answer. Open a file, choose an environment from `http-client.env.json`, and run all requests in the file.
  - `api.http` calls the three requests above and the two errors; `actuator.http` calls the health check. Both work on `local` and on `demo`.
  - `webhook.http` sends a signed `ping`, which the app only logs, and one with a wrong signature. It works on `local` only, because the demo has no secret. Start the app with `TRIAGE_WEBHOOK_SECRET` set, and put the same value in `http/http-client.private.env.json`, which git ignores: `{"local": {"webhookSecret": "<the same value>"}}`.
- **Without IntelliJ**, the HTTP client's command-line version runs in Docker. The first run downloads about 150 MB. `-D` lets `localhost` reach the app on this computer from inside the container. Leave out `webhook.http` and the private file to run without a secret, or use `--env demo`.

```powershell
docker run --rm -v "${PWD}\http:/workdir" jetbrains/intellij-http-client -D --env-file http-client.env.json --private-env-file http-client.private.env.json --env local api.http webhook.http actuator.http
```

It ends with `9 requests completed, 0 have failed tests`.

## Receiving GitHub webhooks (optional)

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

## Syncing on a schedule (optional)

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

## Metrics, logs and dashboards (optional)

While the app runs with the default `local` profile, its metrics are at:

- http://localhost:8080/actuator/metrics, to browse them;
- http://localhost:8080/actuator/prometheus, for Prometheus.

They include the time to triage an issue, the jobs waiting by type, failed job tries, LLM tokens and cost, the GitHub requests left this hour and the circuit breakers. Spring AI adds its own timings of each model call (`gen_ai.client.*`). The list is in [DESIGN §15](DESIGN.md#15-observability).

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

## Switching on a hosted model (optional, costs money)

Everything above runs at $0 on Ollama. A hosted model from Anthropic is implemented behind the `cloud` profile and stays off until you add a key ([ADR-0009](adr/0009-free-by-default-local-models.md)). It goes through the same `llm` gateway, so every call is still logged with its tokens and cost, and the daily budget cap applies.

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

## Running in Docker (optional)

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

## Deploying the demo

The public demo runs the image that CI publishes, on Render's free tier, with a trimmed copy of the development database on Neon's free tier ([ADR-0015](adr/0015-demo-on-render-and-neon-free-tiers.md)). The `demo` profile calls no model and changes nothing. It has no models, no job workers and no sync, and nobody can sign in. The webhook secret, the GitHub token and the reviewer password are ignored even if they are set.

1. **Make the snapshot.** Stop the app first: Postgres copies a database only while nobody is connected to it. Copy the development database, trim the copy with [scripts/demo-snapshot.sql](../scripts/demo-snapshot.sql), and dump it. The script keeps the full text only of issues with a result, and drops every login, comment and knowledge source.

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
