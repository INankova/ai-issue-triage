# ADR-0012: Circuit breakers and rate limiters from Resilience4j, timeouts in the HTTP clients

- **Status:** Accepted
- **Date:** 2026-12-05

## Context

The app depends on two remote services: a language model (Ollama on the `local` profile, Anthropic on `cloud`) and the GitHub REST API. Since P6.1–P6.4, background jobs call both without anyone watching. Before P6.5 each call was protected like this:

- **Timeouts** in the HTTP clients:
  - GitHub: `spring.http.clients.read-timeout`, 30 s;
  - Ollama: its own `triage.llm.read-timeout`, 3 minutes, because a local model on a CPU can take a minute (P3.6);
  - Anthropic: `spring.ai.anthropic.timeout`, 60 s, with no SDK retries.
- **Retries:**
  - GitHub requests were retried by Resilience4j on a 5xx or a network error;
  - GitHub's rate limits were waited out;
  - the job queue retried a failed job after a backoff (P6.2).

What was missing:

- **A stopped or stuck dependency costs a full timeout per call.** Every job keeps trying and filling the log until its tries run out, three minutes per call for a hung Ollama.
- **Nothing kept bursts under a provider's limit.** A hosted model answers a burst over its requests-per-minute limit with `429`, and GitHub has a secondary rate limit for bursts.

## Decision

**Add a circuit breaker and a rate limiter from Resilience4j around chat calls and GitHub requests, in plain code, and keep the timeouts in the HTTP clients.**

- **One `ResilienceRegistries` bean** in `shared` holds a circuit breaker, a rate limiter and a retry registry.
  - Each module asks it for its own named instance (`llm`, `github`) with its own settings.
  - The registries publish every instance as `resilience4j.*` metrics through `resilience4j-micrometer`, and every circuit breaker's state changes are logged.
- **Circuit breakers:** both have the same shape.
  - They judge a count-based window of the last 10 calls once it holds at least 5, and open at 50% failures.
  - Once open, they refuse calls at once for a minute, then let one trial call through. Its result closes the circuit or opens it again.
  - **`github`** sees each HTTP request, retries included. It records only transient failures: 5xx, network errors and timeouts. A `404` or a rate-limit answer is GitHub answering, not GitHub being down. A refused request throws `CallNotPermittedException`, which isn't retried.
  - **`llm`** sees chat calls and records every failed call. Its slow-call threshold is the read timeout: a call slower than that fails anyway, so slow calls can never open the circuit by themselves. That matters because a long issue on a CPU takes a minute.
  - A refused chat call throws the new `LlmUnavailableException`. It is never sent, so it isn't logged in `llm_call` and costs nothing.
    - It deliberately isn't an `LlmException`, which means one failed call. An eval run counts failed calls and carries on; when the model is unavailable it now stops, instead of recording "no answer" for hundreds of calls that were never made.
    - A job fails and is retried after its backoff.
- **Rate limiters:**
  - **`github`:** 10 requests a second, each waiting up to a minute for its turn. That is below GitHub's documented secondary rate limit for the REST API (900 points a minute, one point per `GET`).
  - **`llm`:** only when `triage.llm.resilience.requests-per-minute` is set.
    - The `local` profile sets none: Ollama answers one call at a time, and each job type runs one job at a time.
    - The `cloud` profile sets 50, to be checked against the account's limits in the Claude Console.
    - A call over the limit waits up to `max-wait` (1 minute) for the next minute's permits.
- **Order:**
  - **GitHub:** retry, then GitHub's rate-limit waits, then the rate limiter, then the circuit breaker, then the HTTP request. The breaker comes last so that it times the request alone; a wait for a permit takes milliseconds there.
  - **LLM:** the circuit breaker is asked first, then the rate limiter, so an open circuit refuses at once instead of after a wait of up to a minute for a permit.
    - The gateway does this in three steps: `acquirePermission`, then the call, then `onSuccess` or `onError`.
    - That keeps the permit wait out of the logged latency.
- **Timeouts stay in the HTTP clients.** Resilience4j's `TimeLimiter` works on futures: it stops waiting, but the blocking request goes on and keeps its connection. A read timeout ends the request itself.
- **Embedding calls aren't guarded.** The model runs inside the JVM (ADR-0011), so there is no remote service to protect.

## Alternatives considered

| Option | Pros | Cons |
|---|---|---|
| The Resilience4j Spring Boot integration with `@CircuitBreaker` and `@RateLimiter` annotations | Less code; settings in YAML | Proxies hide which calls are guarded and in which order, and calls within the same class bypass them. Harder to read, test and explain than a few explicit lines |
| Spring Framework 7's built-in `@Retryable` and `@ConcurrencyLimit` | No extra library | No circuit breaker and no rate limiter, the two things this step needs |
| `TimeLimiter` for the timeouts | One library for everything | It times out the wait, not the request. The HTTP clients already have real timeouts |
| A bulkhead per dependency | Caps calls in flight | Already done per job type with a semaphore (P6.1), and the rate limiters bound the rate |
| No circuit breaker: rely on timeouts and job backoff | Nothing new | A hung Ollama costs 3 minutes per call, and every queued job pays it |

## Consequences

- **During an outage:**
  - Jobs still fail and are retried with backoff. With the circuit open they fail in milliseconds instead of after a timeout.
  - After 5 tries (about 7 minutes) a job is `DEAD`, and **Run again** on `/admin/jobs` brings it back.
- **Evals stop** when the model is unavailable. Rerun them once Ollama is back.
- **Circuits are per app instance**, in memory, like the job semaphores. Two instances would each find out about an outage for themselves.
- **The metrics are recorded but not yet visible.** P8.1 exposes them. The names:
  - `resilience4j.circuitbreaker.state` and `resilience4j.circuitbreaker.calls`;
  - `resilience4j.ratelimiter.available.permissions`;
  - `resilience4j.retry.calls`.
- **The fault-injection test found a hidden retry.** `spring.ai.retry.max-attempts: 1` was meant as one attempt since P3.3. Spring AI 2 passes it to Spring Framework's `RetryPolicy.maxRetries`, so it meant one retry, two seconds later. It is now `0`, and the test fails if a second request appears.
- Interview story: *"I injected faults with WireMock: an Ollama that hangs and a GitHub that answers 503. The tests show each call ending at the read timeout, the breaker opening after five failures, and later calls failing in milliseconds without a request. The same test caught a hidden retry in Spring AI's configuration."*
