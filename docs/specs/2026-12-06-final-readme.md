# Final README (P8.8)

- **Status:** implemented ([plan](2026-12-06-final-readme-plan.md))
- **Date:** 2026-12-06

## Why

The README is the first thing a recruiter or a hiring manager sees. They give it about two minutes. Today it is 364 lines:

- a long status list of phases 0–7 at the top;
- about 250 lines of setup;
- three claims the evaluation has since disproved;
- no decisions, no limitations, and a placeholder where the use of AI tools should be.

ROADMAP P8.8: *someone who hasn't seen the project understands it in 2 minutes.*

## Goals

- The top of the README, down to "Getting started", tells what the project is, shows it, gives the measured results, and says what was decided, what doesn't work, and how AI tools were used.
- Every claim matches the evaluation.
- Whoever wants to run the project finds the full guide one link away.

## Non-goals

- A GIF or a video (the author chose screenshots only).
- New measurements: the numbers come from the experiment log as they are.
- Rewriting the setup text: it moves as it is.

## Anti-goals

- A README that oversells: a number without its source, a feature the evaluation showed doesn't work.
- A second overview document next to the README.

## Constraints

- English, in the project's style: short sentences, lists over long paragraphs.
- No issue text in the repository. The screenshots show issue titles from the public demo, which the demo already shows.
- `.\mvnw.cmd verify` stays green.

## Approaches

| | Approach | Trade-off |
|---|---|---|
| **Chosen** | **A README for the reader; the setup guide in `docs/OPERATIONS.md`.** | The README is about 150 lines, and a reader sees the whole story in two screens. The links to the moved sections must change. |
| Rejected | **One long README with the reader's sections first.** | Nothing moves and no link breaks, but it stays about 350 lines, and the documentation and licence sections sit under the setup. |
| Ruled out | **A separate `OVERVIEW.md`.** | On GitHub the README is what people see first. |

The author decided: screenshots only, the AI tools section as drafted below, and approach 1.

## Design

### The README, in order

1. **Title and CI badge.** One sentence: what it is, and that it is measured against the maintainers' labels.
2. **Live demo** link, with the cold-start note. A **screenshot** of an issue page.
3. **What you'll see:** three bullets (the issues with the model's answer next to the maintainers', an issue page with its decision panel, the dashboard), with three more screenshots.
4. **Results:** the existing table and three findings.
5. **How it works:** the existing Mermaid diagram.
6. **Key decisions,** one line each, linked:
   - $0 by default: local models through Ollama; a hosted Claude model is implemented but off (ADR-0009, ADR-0010);
   - PostgreSQL holds the data, the vectors (pgvector) and the job queue (ADR-0003, ADR-0005);
   - every model call goes through one gateway, with logging, cost and a budget cap (ADR-0004);
   - a modular monolith whose boundaries ArchUnit tests enforce (ADR-0008);
   - server-rendered pages: Thymeleaf, htmx and one stylesheet of our own (ADR-0006, ADR-0016);
   - prompt injection is contained by the design and human review, not by the prompt (ADR-0014).
7. **Limitations:**
   - every result waits for a human: the confidence isn't calibrated, so no threshold keeps 95% precision;
   - the 3B model almost never spots an invalid issue (F1 0.039 on test), where the kNN baseline does better (0.315);
   - duplicates: the search finds the original among the 10 nearest for 66% of known duplicates, but the 3B model can't judge which one it is, so a reviewer gets the list;
   - suggested replies: 2 of 28 drafts pass all four criteria; most ask for a stack trace instead of answering;
   - prompt injection: the 3B model follows about half of the hidden instructions in 24 synthetic issues;
   - GitHub returns an issue's current text, which may have changed since it was triaged;
   - the demo is a read-only snapshot on a free server, and its first page after 15 idle minutes takes about 80 seconds.
8. **How I used AI tools:**
   - Claude Code wrote most of the code and documentation, one roadmap step at a time, under the rules in `CLAUDE.md`, one of which is that the author must understand every line;
   - the project, the dataset, the scope and the decisions in the ADRs are the author's: Claude laid out options, the author chose;
   - each change went tests first; the author read the diff and its explanation, then merged it through a pull request with CI green;
   - the hand scores in the reply eval are Claude's, checked by the author, who changed none (ROADMAP P7.4);
   - the author kept a private study guide alongside, not in the repository.
9. **Getting started:** the prerequisites and a quick path of about five commands (build and test, import, embed, classify a few issues, start the app), then a link to `docs/OPERATIONS.md`.
10. **Documentation** (with the new row) and **Data and licence,** as today.

The status list at the top becomes one line.

### Corrections

- "routed by calibrated confidence" → the confidence is reported, and every result goes to a reviewer.
- "an LLM judge over the top candidates" → the judge is measured; with the 3B model the reviewer sees the similar issues instead.
- "Nothing is posted without approval" → nothing is ever posted; an approved reply is copied by hand.

### Screenshots

- Four PNGs in `docs/images/`, at laptop width, from the public demo after the redeploy that brings P8.7: an issue page, the issues list, the review queue, the dashboard.
- Each has alt text that says what it shows.

### `docs/OPERATIONS.md`

- It takes, unchanged: the full list of commands, signing in as a reviewer, webhooks, the scheduled sync, metrics and dashboards, the hosted model, Docker, and deploying the demo.
- The links to those sections change in `CLAUDE.md`, `docs/DESIGN.md` and anywhere else that names a README section.

## Checks

- Every relative link and anchor in the README and `OPERATIONS.md` resolves.
- The part above "Getting started" stays under about 700 words, besides the tables.
- Nothing above contradicts `docs/EVALUATION.md`.
- `.\mvnw.cmd verify` passes.

## Left to the builder

The wording, the exact quick-path commands, the alt texts, and the order of the moved sections in `OPERATIONS.md`.
