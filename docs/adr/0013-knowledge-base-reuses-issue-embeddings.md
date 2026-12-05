# ADR-0013: The knowledge base reuses the issue embeddings

- **Status:** Accepted
- **Date:** 2026-12-05

## Context

Suggested replies (DESIGN §10) draw on closed issues that a maintainer answered. ROADMAP P7.1 asks for these sources to be stored, embedded and searchable. Retrieval starts with vector search only.

A source has two parts:

- **the question:** the issue's title and body;
- **the answer:** the maintainers' comments on it.

The search always starts from a new issue, which is a question.

Every stored issue already has an embedding of its title and the start of its body (P5.1, `issue_embedding`), closed issues included. The `EMBED` job keeps it fresh when the text changes (P6.3).

## Decision

**The knowledge base stores the answers only and searches with the vectors in `issue_embedding`.**

- `knowledge_source` holds one row per checked closed issue: the answer text, or null if no maintainer answered, and when it was checked. It has no vector column.
- `KnowledgeBase.findSources` matches the new issue with earlier questions by their embeddings and returns the answers of the nearest ones. A reply can then use what was answered to a similar question.
- One SQL query joins `issue_embedding`, `knowledge_source` and `issue`, like the similar-issues search (P5.3). This way the HNSW index applies the filters while it searches: answered, still closed, same repository, not the issue itself.
- The reference-doc pages, optional in P7.1, are left out for now.

## Alternatives considered

| Option | Pros | Cons |
|---|---|---|
| A second vector per source, from the question plus the answer | The answer's words can match too | all-MiniLM-L6-v2 reads only the start of a text, so a long body pushes the answer out. It means a second set of vectors to keep fresh. No measurement says it finds better sources |
| A vector of the answer alone | Matches the new issue against how problems were solved | A question and its answer are worded differently ("X fails at startup" against "this is expected because…"). A small model trained on similar sentences matches them poorly |
| Chunked reference-doc pages next to the issues | Covers how-to questions that no issue answered | Needs its own vectors, a download and chunking, and a way to rank doc chunks against issues. Optional in P7.1; the reply eval (P7.4) will show whether replies lack it |

## Consequences

- **No new embeddings.** The knowledge base is ready once the comments are fetched: about 4,700 GitHub requests for the 20,000 imported issues.
- **An issue without an embedding is never found**, neither as a source nor as the issue a reply is for. The pipeline embeds new issues; for an import, run `embed` first.
- **Revisit with the reply eval (P7.4).** If the retrieved sources are often off-topic, try question-plus-answer vectors, or the hybrid search that DESIGN §10 describes.
- Interview story: *"The new issue is a question, so I search among earlier questions with the vectors the duplicate search already uses, and give the model what the maintainers answered there. No second index to build or keep fresh, and the reply eval tells me whether that's good enough."*
