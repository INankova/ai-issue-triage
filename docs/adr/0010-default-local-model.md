# ADR-0010: llama3.2 (3B) stays the default local model

- **Status:** Accepted
- **Date:** 2026-12-01

## Context

ADR-0009 made local models the default, with the size to be chosen by measurement (ROADMAP P3.7). The machine is an AMD Ryzen 5 7530U (6 cores) with 16 GB RAM and no dedicated GPU, so every model runs on the CPU.

P3.6 settled the prompt on `llama3.2` (3B): prompt v1 with structured output. P3.7 runs that same setup on a smaller and a larger model of the same family, on the whole dev split (200 issues, 40 per category). Only the size changes.

| Model | Macro-F1 (dev) | Accuracy | Coverage @ 95% P | Highest threshold's precision | p50 / p95 latency per call | Memory loaded |
|---|---:|---:|---:|---:|---:|---:|
| `llama3.2:1b` | 0.113 | 21.0% | 0% | 20% (at 0.9) | 6.0 s / – ¹ | 1.5 GB |
| **`llama3.2` (3B)** | **0.519** | **57.0%** | 0% | 83% (at 1.0) | **5.5 s / 11.1 s** | **2.6 GB** |
| `llama3.1:8b` | 0.455 | 51.5% | 0% | 67% (at 1.0) | 14.7 s / 31.7 s | 5.6 GB |

¹ The laptop slept during the 1B run, so 15 calls timed out and its latency is not comparable. It doesn't change the result: the 1B model calls 172 of 200 issues a BUG.

Memory is what `ollama ps` reports with a 4,096-token context. All three cost $0. Details are in the [experiment log](../EVALUATION.md#8-experiment-log).

## Decision

**Keep `llama3.2` (3B) as the default** (`spring.ai.ollama.chat.model` in `application-local.yml`).

- **1B is not usable:** it barely beats the majority-class baseline and labels nearly everything a BUG.
- **8B is not better here:** its macro-F1 is 0.06 lower. That gap is within the noise of 200 issues, so the honest reading is "no better", not "worse". But it is 2.7 times slower and needs more than twice the memory, which on a 16 GB laptop competes with Docker and the IDE. A test run would take about 1.5 hours instead of 40 minutes.
- **The test split was not used for the choice.** The decision rests on dev alone, so the reported test number for 3B (0.502) stays honest. 1B and 8B have no test runs.

## Alternatives considered

| Option | Pros | Cons |
|---|---|---|
| `llama3.1:8b` as the default | A bigger model usually knows more; better ENHANCEMENT recall and DOCUMENTATION precision | No better overall on dev; 2.7× slower and 2× the memory; even more overconfident (66% of answers at 1.0) |
| `llama3.2:1b` as the default | Smallest and lightest | Close to useless for this task |
| Tune a new prompt for 8B | It might gain from instructions written for it | Every 8B dev run takes about an hour on this CPU; the prompt work in P3.6 showed wording moves small models little. Not worth it before trying other signals |
| Another model family (for example Qwen) at 7B | Often better at JSON and classification | Another 4.7 GB download and an hour per run; left for later |

## Consequences

- The default needs no change; ADR-0009's "1–4B for iteration" holds, and the measured CPU latency of about 5 s per issue keeps evals practical.
- Model size alone doesn't fix the hard boundary between BUG, QUESTION and INVALID, nor the uncalibrated confidence. Every size predicted INVALID almost never, and no threshold reached 95% precision. The next levers are other signals rather than a bigger model: few-shot examples chosen by similarity (DESIGN §8.3), the kNN baseline and its agreement check (DESIGN §8.5, P5.6), and a hosted model once a key exists (S9).
- Re-run this comparison when the prompt, the hardware or the available models change; the eval command takes the model as `--spring.ai.ollama.chat.model=<name>`.
- Interview story: *"I measured 1B, 3B and 8B on the same 200 issues. The 3B model was as good as the 8B one at a third of the latency, so bigger wasn't better for this task on a laptop."*
