# Retrieval eval: nomic-embed-text on duplicates v1

Started 2026-12-04T11:04:14Z · 273 pairs · 20000 candidate issues · exact cosine search over earlier issues only
· prefixes: query "search_query: ", document "search_document: "

| Metric | All (273) | DUPLICATE_OF (183) | MAINTAINER_REFERENCE (90) |
|---|---:|---:|---:|
| recall@1 | 0.443 | 0.415 | 0.500 |
| recall@5 | 0.659 | 0.628 | 0.722 |
| recall@10 | 0.707 | 0.694 | 0.733 |
| MRR | 0.531 | 0.504 | 0.587 |

Embedding: 20273 texts in PT57M40.623704S (5.9 texts/s).
