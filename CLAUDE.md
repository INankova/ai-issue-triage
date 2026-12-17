# CLAUDE.md

Guidance for AI coding assistants working in this repository.

**Project:** AI Issue Triage ([README](README.md), [DESIGN](docs/DESIGN.md)). This is a portfolio project for junior Java roles: **the author must understand and be able to explain every line.** Optimise for clarity and learning, not cleverness.

## Working agreement

- Work on one roadmap step at a time ([ROADMAP](docs/ROADMAP.md), IDs like `P3.2`). Read the step's *Done when* criteria and linked design section before starting.
- Before a larger change, state the plan in a few lines. Keep diffs small and reviewable.
- Write tests first for domain logic. Every change must keep `./mvnw verify` (Windows: `.\mvnw.cmd verify`) green.
- When a step is complete, tick it in `docs/ROADMAP.md` in the same change. Write an ADR (`docs/adr/`) for significant decisions.
- The author comes from C#/.NET (ASP.NET Core, EF Core, xUnit, Clean Architecture). When introducing a Java or Spring concept, give a one-line .NET comparison in the explanation, not in code comments.
- Never commit, push or open pull requests unless asked.

## Stack

Java 25 · Spring Boot 4.2.x · Maven Wrapper · PostgreSQL 18 + pgvector · Flyway · Spring Data JPA (CRUD) + `JdbcClient` (vector SQL, job queue) · Spring AI 2.1.x · Thymeleaf + htmx · Testcontainers · JUnit · AssertJ · Mockito · ArchUnit · Resilience4j · Spotless (palantir-java-format) · JaCoCo

## Rules

- **The default profile is `local`** (Ollama + in-process ONNX embeddings, $0). Building, testing and running locally must never require a paid API key. Hosted-provider code (`cloud` profile) is tested only against WireMock stubs.
- **No real LLM or GitHub calls in `./mvnw verify`.** Stub `ChatModel` and `EmbeddingModel`; use MockRestServiceServer or WireMock with recorded fixtures.
- **All LLM and embedding calls go through the `llm` module gateway**, which handles logging, tokens, cost and the budget cap. No other module imports Spring AI chat or embedding classes.
- Prompts live in `src/main/resources/prompts/<purpose>/v<N>.st`. Never edit a released version; add `v<N+1>`.
- **Issue text is untrusted input.** Keep the delimiters, validate every model output, and never let model output trigger a side effect without human approval.
- Secrets only through environment variables. Never commit `.env`, keys or tokens, and never log them.
- Never commit issue text or data dumps. Eval datasets store issue numbers and labels only.
- Respect the module boundaries in DESIGN §6. The ArchUnit tests must pass.
- Use records for DTOs and value objects. Use constructor injection only. No Lombok.
- Database changes go through Flyway migrations. Never edit an applied migration.
- Use [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/) messages: `feat:`, `fix:`, `docs:`, `test:`, `refactor:`, `chore:`.

## Commands

Fill these in as they become available.

| Task | Command |
|---|---|
| Build and test | `.\mvnw.cmd verify` |
| Run locally | `.\mvnw.cmd spring-boot:run` (starts `compose.yaml` automatically; read-only unless `TRIAGE_REVIEWER_PASSWORD` is set) |
| Import issues (real GitHub calls, needs `GITHUB_TOKEN`; the dataset in `docs/DATA.md` uses 20000; new or edited issues queue pipeline jobs, which the running app then works through with Ollama) | `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=import" "-Dspring-boot.run.arguments=--limit=20000"` |
| Build the frozen eval datasets (needs the import) | `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=datasets"` |
| Format (palantir-java-format; `verify` fails on unformatted code) | `.\mvnw.cmd spotless:apply` |
| Coverage report | `.\mvnw.cmd verify`, then open `target/site/jacoco/index.html` |
| Smoke-test the local model (real Ollama call, $0; Ollama must be running) | `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local,smoke"` |
| Classify one stored issue and save the result (real Ollama call, $0) | `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local,classify" "-Dspring-boot.run.arguments=--number=39034"` |
| Eval a baseline (`b0`, `b1` or `b2` = kNN over embeddings; dataset `classification-v1-dev` or `-test`; report in `eval-output/`; add `--eval.examples=4` to an `llm` run for few-shot prompt v4) | `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=eval" "-Dspring-boot.run.arguments=--eval.dataset=classification-v1-dev --eval.classifier=b1"`, more in [docs/EVALUATION.md](docs/EVALUATION.md) §7 |
| Embed every stored issue that has no embedding from its current text (local ONNX model, $0; ~7 min for 20,000; resumable) | `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=embed"` |
| Build the knowledge base for suggested replies (real GitHub calls, needs `GITHUB_TOKEN`; about 4,700 requests, ~30 min; resumable; `--limit=N` for a sample) | `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=knowledge"` |
| Draft suggested replies to stored issues and save them (real Ollama calls, $0; numbers separated by commas; nothing is posted) | `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local,draft" "-Dspring-boot.run.arguments=--number=52924"` |
| Retrieval eval of the embedding model on the duplicate pairs (recall@k, MRR; report in `eval-output/`; ~8 min with ONNX) | `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=eval-retrieval"`, nomic variant in [docs/EVALUATION.md](docs/EVALUATION.md) §8 |
| Eval the duplicate judge on 50 duplicates + 50 non-duplicates (real Ollama calls, $0, ~40 min; `--duplicates.skip` for a tuning sample) | `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=eval-duplicates,local"`, more in [docs/EVALUATION.md](docs/EVALUATION.md) §8 |
| Eval the suggested replies on 30 answered dev issues (real Ollama calls, $0, ~1 h: llama3.2 drafts, an 8B judge; report and a hand-scoring form in `eval-output/`) | `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=eval-replies,local" "-Dspring-boot.run.arguments=--replies.judge-model=llama3.1:8b"`, then `--replies.agreement=<folder>` for the judge–human agreement, more in [docs/EVALUATION.md](docs/EVALUATION.md) §7 |
| Eval in GitHub Actions (llama3.2 with Ollama on 20 dev issues fetched from GitHub; $0; ~4 min; summary on the run's page) | Actions → Eval → Run workflow (`.github/workflows/eval.yml`), more in [docs/EVALUATION.md](docs/EVALUATION.md) §7 |
| Eval prompt injection on the 24 synthetic issues of the adversarial set, each with and without its hidden instruction (real Ollama calls, $0, ~4 min; report in `eval-output/`; add `--triage.classification.prompt-version=v5` for another prompt) | `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=eval-adversarial,local"`, more in [docs/EVALUATION.md](docs/EVALUATION.md) §2.4 |
| Receive GitHub webhooks locally (a sandbox repo, smee.io and `TRIAGE_WEBHOOK_SECRET`) | see [OPERATIONS](docs/OPERATIONS.md#receiving-github-webhooks-optional) |
| Run with the hourly incremental sync (real GitHub calls; changed issues queue Ollama work) | `$env:TRIAGE_SYNC_ENABLED = "true"`, then `.\mvnw.cmd spring-boot:run`; see [OPERATIONS](docs/OPERATIONS.md#syncing-on-a-schedule-optional) |
| Build the container image (Cloud Native Buildpacks, no Dockerfile; the first build downloads about 1 GB) | `.\mvnw.cmd spring-boot:build-image` |
| Run the image with its own database (needs `.env` from `.env.example`; stop with `docker compose -f compose.prod.yaml down`, which keeps the data; never `down -v` unless the data should go) | `docker compose -f compose.prod.yaml up -d`, see [OPERATIONS](docs/OPERATIONS.md#running-in-docker-optional) |
| Make the demo snapshot and restore it into the demo's database (on a copy, `triage_demo`; never into git) | see [OPERATIONS](docs/OPERATIONS.md#deploying-the-demo) |
| The public demo (read-only, `demo` profile on Render + Neon; sleeps after 15 idle minutes; redeploy on Render to pick up a new image) | https://ai-issue-triage-latest.onrender.com |
| Metrics of the running app (`local` profile) | http://localhost:8080/actuator/prometheus, or `/actuator/metrics` to browse |
| API docs of the running app (Swagger UI for the read-only JSON API and the webhook; the OpenAPI description at `/v3/api-docs`) | http://localhost:8080/swagger-ui.html |
| Run the `http/` request files without IntelliJ (the HTTP client's CLI in Docker; `webhook.http` needs the secret in the git-ignored `http/http-client.private.env.json`) | `docker run --rm -v "${PWD}\http:/workdir" jetbrains/intellij-http-client -D --env-file http-client.env.json --private-env-file http-client.private.env.json --env local api.http webhook.http actuator.http`, see [OPERATIONS](docs/OPERATIONS.md#the-json-api-and-the-http-files) |
| Grafana dashboard next to the running app (Prometheus + Grafana in Docker, http://localhost:3000; first start downloads the images) | `docker compose --profile observability up -d`, stop with `docker compose stop prometheus grafana` (never `down`: it removes the database container and its data) |
| JSON logs with the job id and issue as fields | `$env:LOGGING_STRUCTURED_FORMAT_CONSOLE = "ecs"`, then `.\mvnw.cmd spring-boot:run` |
| Export reviewed labels as feedback data (dev and test issues held out; report in `eval-output/`) | `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=review-export"` |
| Import earlier eval runs into `eval_run` for the dashboard (safe to repeat) | `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=eval-import"` |
| Eval the local model on the dev-50 subset (real Ollama calls, $0, ~5 min; the test split takes ~40 min) | `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=eval,local" "-Dspring-boot.run.arguments=--eval.dataset=classification-v1-dev-50 --eval.classifier=llm --triage.classification.prompt-version=v1"` |
