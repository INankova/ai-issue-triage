# ADR-0011: all-MiniLM-L6-v2 (ONNX) stays the embedding model

- **Status:** Accepted
- **Date:** 2026-12-04

## Context

DESIGN §9 started with the in-process ONNX model all-MiniLM-L6-v2 (384 dimensions), the simplest to run, and left the final choice to a measurement against Ollama's nomic-embed-text (768 dimensions). Both are free. ROADMAP P5.4 is that measurement.

The `eval-retrieval` command embeds all 20,000 stored issues with one model, through the llm gateway and with the same `EmbeddingText` preprocessing. For each of the 273 duplicate pairs of dataset v1 (EVALUATION §2.3) it searches the issues created before the duplicate, exactly, by cosine similarity and without an index. Then it records where the original ranked. Only the model changes. nomic-embed-text gets the task prefixes it was trained with (`search_query: ` for the duplicate, `search_document: ` for the candidates); all-MiniLM-L6-v2 uses none. The machine is the same laptop CPU as ADR-0010 (AMD Ryzen 5 7530U, 16 GB, no GPU).

| Model | recall@1 | recall@5 | recall@10 | MRR | Embedding speed | Dimensions | Runs in |
|---|---:|---:|---:|---:|---:|---:|---|
| **all-MiniLM-L6-v2 (ONNX)** | 0.414 | 0.582 | 0.656 | 0.489 | **46 texts/s** (20,000 in 7 min) | 384 | the JVM |
| nomic-embed-text (Ollama) | 0.443 | **0.659** | **0.707** | **0.531** | 5.9 texts/s (20,000 in 58 min) | 768 | Ollama |

Paired over the same 273 pairs, by McNemar's test on the pairs only one model got right:
- top 5: 37 only nomic against 16 only ONNX (χ² 8.3, p ≈ 0.004);
- top 10: 29 against 15 (χ² 4.5, p ≈ 0.035);
- top 1: 35 against 27, within the noise.

So nomic-embed-text finds the original more often, and the difference is real at k = 5 and k = 10. The reports are in [docs/eval-results](../eval-results/) and the [experiment log](../EVALUATION.md#8-experiment-log).

## Decision

**Keep all-MiniLM-L6-v2 on ONNX** (`spring.ai.model.embedding: transformers`), and let the duplicate judge (P5.5) read the **top 10** candidates instead of 5.

- **The top 10 of ONNX recovers the gap.** ONNX's recall@10 (0.656) equals nomic's recall@5 (0.659). The judge's job is to pick the original out of the candidates, so what matters is that the original is among them. Five more candidates cost a longer judge prompt, not a different model.
- **It is 8 times faster on this CPU.** A full backfill or retrieval eval takes 7 minutes instead of an hour. That keeps P5.5 and P5.6 iterations practical on a laptop.
- **It runs inside the JVM.** A server that embeds new issues (webhooks, P6) needs no Ollama next to it. The read-only demo (DESIGN §13) needs nothing at all, as the vectors are stored.
- **No migration and no re-embedding.** `issue_embedding` stays `vector(384)`.

## Alternatives considered

| Option | Pros | Cons |
|---|---|---|
| nomic-embed-text as the default | +7.7 points recall@5 and +5.1 recall@10, significant; Ollama is already needed for local classification; no DJL or PyTorch download | 8× slower embedding on CPU; 768 dimensions need migration V10 and an hour of re-embedding; every server that embeds needs Ollama |
| A hosted embedding model | Probably better than both | Costs money and needs a key; against "free by default" (ADR-0009). Can be measured after S9 |
| Tune the preprocessing or nomic's prefixes (for example `clustering: ` on both sides) | Might narrow or widen the gap | Each nomic run takes an hour; first see how far the judge gets with the top 10 |

## Consequences

- DESIGN §9 step 4: the judge gets the top 10 candidates. The "Similar earlier issues" panel keeps showing 5, which is enough for a person to scan.
- Spring AI Transformers still downloads the PyTorch CPU libraries through DJL on first use (DESIGN §9); that is a one-time cost per machine.
- **Switching later is a configuration change plus a migration.** Set `spring.ai.model.embedding: ollama` with `spring.ai.ollama.embedding.model: nomic-embed-text` and the `triage.llm.embedding.*` names, add a migration that changes the column to `vector(768)` and rebuilds the HNSW index, then run `embed`. Revisit if the judge's recall at 10 falls short, or if a server with Ollama becomes the deployment target.
- Re-run the comparison when the preprocessing or the candidate models change; the command takes the model as `--spring.ai.model.embedding=…`.
- Interview story: *"nomic-embed-text was measurably better at finding duplicates, but eight times slower on my laptop. I kept the small in-process model and let the LLM judge read ten candidates instead of five, which closes the recall gap at no extra infrastructure."*
