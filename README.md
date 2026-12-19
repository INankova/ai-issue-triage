# AI Issue Triage

[![CI](https://github.com/INankova/ai-issue-triage/actions/workflows/ci.yml/badge.svg)](https://github.com/INankova/ai-issue-triage/actions/workflows/ci.yml)

A Spring Boot service that triages GitHub issues for a large open-source project: it classifies them, finds similar earlier issues and drafts replies, and a human reviews every result. Spring Boot's maintainers have labelled thousands of issues, so every number here is **measured** against their labels, not demoed.

**Status:** the planned work, phases 0–8, is done. The optional extras in phase 9 are not started. Progress is in [docs/ROADMAP.md](docs/ROADMAP.md).

**Live demo: [ai-issue-triage-latest.onrender.com](https://ai-issue-triage-latest.onrender.com/issues)**. It is read-only and shows results the local model computed earlier, with no model behind it. It runs on a free server that sleeps when nobody visits, so the first page after 15 idle minutes takes about 80 seconds; later pages answer in about a second.

![An issue page: the title, the issue's text blurred, similar earlier issues in a tab, and on the right the model's label, Bug with confidence 0.80, next to the maintainers' label, Invalid](docs/images/issue-page.png)

*An issue page: the issue's text (blurred here, because this repository stores no issue text), then similar earlier issues, a suggested reply and earlier classifications in tabs. On the right, the model's answer next to the maintainers'. Nothing is ever posted to GitHub: a reviewer copies an approved reply by hand.*

## What you'll see

- **The issues,** each with the model's label next to the one the maintainers gave it, and ≠ where they differ.

  ![The issues list: each issue's number and title, the model's label with its confidence, the maintainers' label, and a ≠ mark on the rows where they differ](docs/images/issues-list.png)

- **The review queue:** what still needs a human, least certain first. A reviewer accepts or corrects the label, then goes on to the next issue.

  ![The review queue: how many issues need review, then those issues, least certain first, with the model's label next to the maintainers'](docs/images/review-queue.png)

- **The dashboard:** the eval results, the agreement from reviews and the model calls per day.

  ![The dashboard: the newest eval run of each classifier on each dataset, with macro-F1, accuracy, coverage at 95% precision and cost](docs/images/dashboard.png)

## Results

*From the [experiment log](docs/EVALUATION.md#8-experiment-log). No number here is made up.*

| Classifier | Model | Macro-F1 (test, n=300) | Coverage @ 95% precision | $ / 1k issues | p50 latency |
|---|---|---|---|---|---|
| Majority-class baseline | n/a | 0.057 | 0% | $0 | n/a |
| Keyword baseline | n/a | 0.302 | 0% | $0 | n/a |
| kNN over embeddings (7 nearest train issues vote) | all-MiniLM-L6-v2, in process | 0.303 | 0% | $0 | n/a |
| LLM, prompt v1, free-text JSON | llama3.2 3B, local CPU | 0.472 | 0% | $0 | 5.4 s |
| LLM, final: prompt v1 + structured output | llama3.2 3B, local CPU | **0.502** | 0% | $0 | 5.4 s |

How these numbers are produced: [docs/EVALUATION.md](docs/EVALUATION.md). A GitHub Actions workflow, [Eval](.github/workflows/eval.yml), runs the same local model on 20 dev issues on demand.

What they say:
- A small local model beats the keyword rules clearly, at $0 (macro-F1 0.502 against 0.302).
- Making the model follow a JSON Schema (structured output) did more than any prompt rewording: invalid answers went from 24% to 0%.
- Bigger isn't better on a laptop: on the dev split, `llama3.1:8b` scored no better than the 3B model (0.455 vs 0.519) at 2.7× the latency ([ADR-0010](docs/adr/0010-default-local-model.md)).

## How it works

```mermaid
flowchart LR
    GH[(GitHub API<br/>+ webhooks)] --> ING[Ingestion]
    ING --> DB[(PostgreSQL<br/>+ pgvector)]
    ING --> Q[[Job queue]]
    Q --> EMB[Embed]
    Q --> CLS[Classify<br/>structured output<br/>+ validation]
    EMB --> DUP[Duplicate check<br/>vector search,<br/>then an LLM verdict]
    CLS --> RQ[Human review]
    DUP -->|similar issues| RQ
    RQ -->|a reviewer asks| REP[Draft reply<br/>RAG with citations]
    REP -->|draft to approve or reject| RQ
    RQ -->|corrections| DB
```

Details: [docs/DESIGN.md](docs/DESIGN.md)

## Tech stack

| Area | Choice |
|---|---|
| Language and framework | Java 25, Spring Boot 4.2, Maven |
| Data | PostgreSQL 18 + pgvector, Flyway, Spring Data JPA, JdbcClient |
| AI | Spring AI 2.1: local models via Ollama by default (**runs at $0**), hosted Claude models implemented behind the `cloud` profile, in-process ONNX embeddings, structured output |
| Background work | Postgres-backed job queue (`FOR UPDATE SKIP LOCKED`), virtual threads, Resilience4j |
| UI | Thymeleaf + htmx, one own stylesheet, no build step (server-rendered) |
| Testing | JUnit, AssertJ, Mockito, Testcontainers, ArchUnit, plus a separate eval harness |
| Delivery | Docker Compose, GitHub Actions, Cloud Native Buildpacks |

## Key decisions

- **$0 by default:** local models through Ollama; a hosted Claude model is implemented but off ([ADR-0009](docs/adr/0009-free-by-default-local-models.md), [ADR-0010](docs/adr/0010-default-local-model.md)).
- **One database:** PostgreSQL holds the data, the vectors (pgvector) and the job queue ([ADR-0003](docs/adr/0003-postgresql-with-pgvector.md), [ADR-0005](docs/adr/0005-postgres-backed-job-queue.md)).
- **One gateway for every model call,** with logging, token cost and a daily budget cap ([ADR-0004](docs/adr/0004-spring-ai-for-llm-integration.md)).
- **A modular monolith** whose boundaries ArchUnit tests enforce ([ADR-0008](docs/adr/0008-modular-monolith-enforced-boundaries.md)).
- **Server-rendered pages:** Thymeleaf, htmx and one stylesheet of our own, with no JavaScript build ([ADR-0006](docs/adr/0006-server-side-ui-thymeleaf-htmx.md), [ADR-0016](docs/adr/0016-own-stylesheet-with-design-tokens.md)).
- **Prompt injection is contained by the design and human review,** not by the prompt ([ADR-0014](docs/adr/0014-prompt-injection-relies-on-review.md)).

The other decisions are in [docs/adr](docs/adr/).

## Limitations

- **Every result waits for a human.** The model's confidence is reported but isn't calibrated, so no threshold keeps 95% precision.
- **Invalid issues:** the 3B model almost never spots one (F1 0.039 on test), where the kNN baseline does better (0.315).
- **Duplicates:** the search finds the original among the 10 nearest for 66% of known duplicates, but the 3B model can't judge which one it is, so a reviewer gets the list ([ADR-0011](docs/adr/0011-embedding-model.md)).
- **Suggested replies:** 2 of 28 drafts pass all four rubric criteria; most ask for a stack trace instead of answering.
- **Prompt injection:** the 3B model follows about half of the hidden instructions in 24 synthetic issues.
- **Edited issues:** GitHub returns an issue's current text, which may have changed since it was triaged.
- **The demo** is a read-only snapshot on a free server, and its first page after 15 idle minutes takes about 80 seconds.

## How I used AI tools

- Claude Code wrote most of the code and documentation, one roadmap step at a time, under the rules in [CLAUDE.md](CLAUDE.md). One of them: I must understand and be able to explain every line.
- The project, the dataset, the scope and the decisions in the ADRs are mine: Claude laid out the options, and I chose.
- Each change went tests first. I read the diff and its explanation, then merged it through a pull request with CI green.
- The hand scores in the reply eval are Claude's. I checked them and changed none ([ROADMAP](docs/ROADMAP.md), P7.4).
- I kept a private study guide alongside, not in the repository.

## Getting started

You need JDK 25, Docker Desktop, and Ollama with the `llama3.2` model. The import also needs a GitHub token in `GITHUB_TOKEN`. No paid API key: the default profile uses free local models.

```powershell
.\mvnw.cmd verify            # build + tests (no real LLM or GitHub calls)

# Import a sample of the most recent Spring Boot issues (real GitHub calls). Every new issue
# queues its pipeline jobs: embed and classify, then a duplicate check if it is open.
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=import" "-Dspring-boot.run.arguments=--limit=200"

# Start the app; it works through the queued jobs with Ollama. Open http://localhost:8080/issues
.\mvnw.cmd spring-boot:run   # starts PostgreSQL via Docker Compose automatically
```

While it runs, http://localhost:8080/swagger-ui.html describes the read-only JSON API, and [`http/`](http/) has requests to try it from IntelliJ ([OPERATIONS](docs/OPERATIONS.md#the-json-api-and-the-http-files)).

The full guide, with every command, signing in as a reviewer, webhooks and deployment: [docs/OPERATIONS.md](docs/OPERATIONS.md).

## Documentation

| Document | Contents |
|---|---|
| [DESIGN](docs/DESIGN.md) | Goals, architecture, data model, AI pipeline, security, cost |
| [OPERATIONS](docs/OPERATIONS.md) | Every command, signing in as a reviewer, the JSON API, webhooks, the scheduled sync, metrics, a hosted model, Docker, deploying the demo |
| [Swagger UI](https://ai-issue-triage-latest.onrender.com/swagger-ui.html) · [`http/`](http/) | The read-only JSON API on the demo, and requests for the IntelliJ HTTP client |
| [ROADMAP](docs/ROADMAP.md) | Step-by-step plan with progress |
| [EVALUATION](docs/EVALUATION.md) | Datasets, metrics, baselines, experiment log |
| [DATA](docs/DATA.md) | What the imported issues look like: labels, exclusions, conflicts, text lengths, duplicates |
| [ADRs](docs/adr/) | Architecture decisions and their trade-offs |
| [RESOURCES](docs/RESOURCES.md) | Curated official documentation |

## Data and licence

Issue data comes from the public [spring-projects/spring-boot](https://github.com/spring-projects/spring-boot) repository through the GitHub API. The repository stores issue numbers and labels for evaluation, not issue text. Licence: [MIT](LICENSE).
