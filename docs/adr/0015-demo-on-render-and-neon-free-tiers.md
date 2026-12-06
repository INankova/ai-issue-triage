# ADR-0015: The public demo runs on the free tiers of Render and Neon

- **Status:** Accepted
- **Date:** 2026-12-06

## Context

Goal G6 asks for a public, read-only demo, and the budget is $0 ([ADR-0009](0009-free-by-default-local-models.md)). The demo serves results computed earlier on the development machine and calls no model, so a server needs only two things:

- **The app.** In a container with 512 MB, and without the ONNX embedding model, it uses about 250–330 MB.
- **PostgreSQL with pgvector.** The trimmed snapshot takes 94 MB.

The free options in December 2026, from their own pricing pages where they give the numbers:

| Option | What is free | The catch |
|---|---|---|
| **Render** web service | One instance with 512 MB and 0.1 CPU (third-party sources; Render's docs don't state the size), 750 instance hours a month, no card required according to third-party sources | Sleeps after 15 minutes without traffic and takes about a minute to wake. Its free Postgres is deleted 30 days after creation. |
| **Neon** Postgres | 1 GB per project, 100 compute hours a month, pgvector included | Suspends after 5 idle minutes and wakes within a few hundred milliseconds. Running out of compute hours suspends it until the next month; the data stays. |
| Fly.io | $5 of usage a month once a card is added; a 512 MB machine costs about $3.69 a month when it runs all the time | Needs a card |
| Koyeb | One 512 MB instance | Needs a card, which a $29 hold checks (third-party sources) |
| Oracle Cloud Always Free | Two Arm VMs with 2 OCPUs and 12 GB in all | Needs a card. Idle instances can be reclaimed, the image has to be built for Arm, and TLS, updates and backups are ours to run. |
| Hugging Face Spaces | Docker Spaces on free CPU, as the docs describe them | Since July 2026 forum reports say free Docker Spaces need a paid plan |

A tenth of a CPU is the hard part. The image from P8.3 needed **204 seconds** to start on `docker run --cpus 0.1 --memory 512m`, and with the buildpack's default 250 threads and 240 MB code cache its memory calculator refused to start the JVM in 512 MB at all.

## Decision

**Render's free web service runs the image, and Neon's free plan holds the database.** Both cost nothing, and neither asked for a card at sign-up. Render holds no data, and Neon's database doesn't expire. Both run in Frankfurt, close to each other.

- **The image comes from GitHub Container Registry.** After every push to `main` whose tests pass, CI builds the image and publishes `ghcr.io/inankova/ai-issue-triage:latest`, also tagged with the commit hash. It uses the workflow's own `GITHUB_TOKEN`, not a personal token. Render runs the image without building anything.
- **The `demo` profile makes the app read-only and model-free by configuration, not by leaving variables unset.**
  - There is no chat and no embedding model (`spring.ai.model.*: none`), so the `llm` gateway refuses every call before it starts.
  - The job workers and the sync are off.
  - The webhook secret, the GitHub token and the reviewer password are empty even if the host sets them.
  - The header says it's a read-only demo and has no sign-in link.
  - `robots.txt` asks crawlers to stay away.
  - Only `/actuator/health` is exposed.
  - `DemoProfileTests` starts the app with only `src/main/resources` and checks each of these.
- **One rate limit for all visitors:** 20 requests a second, then `429`, the health check exempt (`RateLimitFilter`). It uses Resilience4j, already in the project (ADR-0012), instead of the Bucket4j DESIGN §13 first named. A limit per visitor would need each visitor's address behind Render's proxy and a bounded map of limiters. That isn't worth it for a demo whose worst case is a slow page, not a bill.
- **The snapshot is a trimmed copy of the development database, and it never touches git.**
  - `scripts/demo-snapshot.sql` runs on a copy (`triage_demo`), and `DemoSnapshotScriptTests` checks it.
  - Full text stays only for issues with a result: 57 of 20,001. The others keep their number, title, state, link and embedding, which the similar-issues panel needs. Every login, comment and knowledge source goes, and so do the work queue and the import history.
  - `pg_dump` and `pg_restore`, run inside the development database's container, carry the copy to Neon. Restoring it into an empty pgvector container took 5 seconds.
- **Startup is tuned for a tenth of a CPU.** All measured locally on the same `--cpus 0.1 --memory 512m` container:

  | Setting | Started in | Memory after start |
  |---|---:|---:|
  | The P8.3 image, with 40 threads and a 64 MB code cache so that the JVM fits | 204 s | 331 MiB |
  | + only the C1 compiler (`-XX:TieredStopAtLevel=1`) | 88 s | 257 MiB |
  | + the AOT cache (chosen) | **42 s** | 256 MiB |

  - **The AOT cache:** Java 25, `BP_JVM_AOTCACHE_ENABLED`. While the buildpack builds the image, it starts the app once and records the classes it loads. That training run has no database, so Flyway is off there, and Hibernate gets the dialect instead of asking the database.
  - **G1 is pinned at both ends.** On a small server the JVM would pick the Serial collector. That collector couldn't load the cache G1 had recorded, and the JVM stopped with "Unable to use AOT cache".
  - **The host sets the rest, as it fits only a small server:** `BPL_JVM_THREAD_COUNT=40` and `JAVA_TOOL_OPTIONS=-XX:ReservedCodeCacheSize=64M -XX:TieredStopAtLevel=1`.
  - **Lazy initialization was rejected.** It saved 15 more seconds at startup but made the first page take 11 s instead of 5 s, and it would move startup errors to the first visitor.

## Alternatives considered

| Option | Pros | Cons |
|---|---|---|
| **Render + Neon (chosen)** | $0, no card; Render runs a prebuilt image; Neon keeps the data and has pgvector | Cold starts after 15 idle minutes; 0.1 CPU makes startup slow, even tuned |
| Render's own Postgres | One provider | Deleted 30 days after creation |
| Fly.io | A shared CPU, far more than a tenth of one, so a faster start; about $0 with machines that stop when idle | Needs a card, and a mistake costs money |
| Oracle Cloud Always Free | 12 GB and 2 CPUs: even Ollama would fit | Needs a card; idle instances can be reclaimed; Arm images; we run TLS, updates and backups ourselves |
| A video and the one-command local run only | Nothing to host | Recruiters can't click around; ROADMAP P8.4 keeps it as the fallback |
| Bucket4j, one limit per visitor | Fair: one busy visitor can't slow the others | A new dependency, the visitor's address behind a proxy, and a bounded map of limiters, for a demo with no model calls |

## Consequences

- **The first visit after 15 quiet minutes is slow.** Render takes about a minute to wake, the app about 40 seconds to start, and the first page about 5 seconds. Later pages answer in under a second. Measured on the live demo after 18 idle minutes: 82 s for the first page, 0.8 s for the next. The README says so next to the link.
- **Neon's 100 compute hours a month are the limit to watch.** The pool closes idle connections after a minute, so the database can suspend between visits, and `robots.txt` keeps polite crawlers out. If the hours run out, the demo stops until the next month, and the data stays.
- **The demo shows the text of 57 public issues** from `spring-projects/spring-boot`, each linked to GitHub, and no logins or comments. The repository still holds no issue text.
- **The image grew by the 148 MB cache, and every image build includes the training run.** The image needs G1 to start; the buildpack sets it.
- **New results reach the demo by repeating the snapshot** and restoring it with `--clean`.
- **If Render's free tier changes,** the same image runs on Fly.io with the same variables. Otherwise P8.4's fallback holds: the video and the local run.
