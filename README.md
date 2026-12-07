# Global Trade Intelligence (GTI)

A small platform for exploring ten strategic commodities (gold, silver, platinum, copper, crude oil, natural gas,
wheat, corn, soybeans, aluminum): price history, import/export flows, and an AI assistant that answers with
**cited documents (RAG)** and **market-data tools (MCP)**.

> **Data notice.** Prices and trade flows shipped with the app are **synthetic samples** (`source = SAMPLE-SYNTHETIC`),
> generated only to demonstrate the system. They are not real statistics. The assistant says so when it uses them.
> Not financial advice.

## Architecture

```
React (Vite, :5173)
      |  /api/**   header Authorization: Bearer <JWT>
      v
API Gateway :8080 (Spring Cloud Gateway)  ---- Eureka :8761 (service discovery)
      |  routes by path, resolved through Eureka (lb://)
      +--> commodity-service :8081  PostgreSQL   REST + **MCP server** (Streamable HTTP, /mcp)
      +--> rag-service       :8084  Qdrant       ingestion + advanced retrieval (Gemini embeddings)
      +--> assistant-service :8085               Gemini chat; calls rag-service (REST) and commodity-service (**MCP client**)
```

| Service | Responsibility |
|---|---|
| `discovery-server` | Eureka registry |
| `gateway-service` | Single entry point, routes, CORS, **JWT verification and role checks** |
| `user-service` | Accounts (BCrypt-hashed passwords), login, registration, JWT issuing |
| `commodity-service` | Commodity catalog, prices, trade flows (JPA + PostgreSQL). Publishes the same data as 4 MCP tools |
| `rag-service` | Upload, text extraction, chunking, embeddings, Qdrant, retrieval pipeline, manifest |
| `assistant-service` | Orchestrates one question: document retrieval + MCP tools + Gemini, returns answer, sources, warnings |
| `frontend` | Dashboard, Commodities, Global Trade, Market Analysis, AI Assistant, Document Library |

**Stack:** Java 21, Spring Boot 4.0.7, Spring Cloud 2025.1.2 (Eureka, Gateway), Spring AI 2.0.0, Google Gemini
(chat + embeddings), Qdrant, PostgreSQL, Docker Compose, Maven, React + TypeScript, Micrometer/Prometheus metrics.

## RAG pipeline (rag-service)

Ingestion (`POST /api/documents`):
1. Validate name, size and **content signature** (PDF / DOCX / TXT).
2. SHA-256 checksum; the same file again is **skipped** (idempotent).
3. Extract text (PDF per page with PDFBox in reading order, so multi-column pages stay readable; DOCX/TXT with Tika).
4. Structure-aware chunking (paragraphs packed up to N words, configurable **overlap**).
5. Chunk metadata: `doc_id, title, source, page, chunk_index, version, checksum, commodity, category, country, publication_year`.
6. Embed and store in Qdrant. A changed file is indexed **first**, then the old chunks are deleted, so a failure keeps the old version.
7. A JSON **manifest** (plus a copy of the original file, for re-indexing) records doc_id, checksum, version, timestamp, embedding model, chunk ids.
8. Files above 10 MB return `202` and are processed on a background virtual thread.

Retrieval (`POST /api/rag/search`):
normalize query (polite prefixes, `?`) -> acronym expansion from an editable dictionary (`app.rag.acronyms`)
-> **multi-query expansion** (LLM, with timeout and fallback) -> filtered vector search per query
-> **reciprocal rank fusion** -> similarity threshold ("no document is similar enough")
-> **LLM rerank** (fallback to original order) -> **neighbour stitching** with overlap removal and a token budget
-> **citation headers** `[Source: file.pdf, Version: 1, Page: 3]`.

Safe metadata filtering: the request is parsed into a validated `SearchFilters` object (whitelisted fields
`commodity, category, country, yearFrom`); raw strings never reach the vector store as filter syntax.

## MCP

`commodity-service` is an MCP server (Spring AI, Streamable HTTP, `http://localhost:8081/mcp`) with tools:
`list_commodities`, `get_price_history`, `get_trade_flows`, `compare_commodities`. Errors are returned as data
(`commodity_not_found`) so the model can react. `assistant-service` is the MCP client; a client-side allowlist
(`McpToolFilter`) and a code-enforced tool-call budget limit what the model can do.
You can also inspect the server with the MCP Inspector: `npx @modelcontextprotocol/inspector` and connect to
`http://localhost:8081/mcp` (Streamable HTTP).

## Run it

Prerequisites: Java 21, Maven 3.9, Docker Desktop, Node 20+, a free Gemini API key
(<https://aistudio.google.com/apikey>).

```powershell
cp .env.example .env        # set GEMINI_API_KEY, POSTGRES_PASSWORD, JWT_SECRET, ADMIN_PASSWORD
docker compose up --build -d
docker compose ps
cd frontend; npm install; npm run dev     # http://localhost:5173 ; sign in as ADMIN_USERNAME / ADMIN_PASSWORD, or create an account
```

Then open **Documents**, upload the files in `sample-docs/` (set commodity, e.g. `copper`), and ask the assistant:
*"What factors influence copper prices?"* (documents) or *"Compare gold and copper in 2022"* (MCP tools).

Without Docker for the Java services: start `postgres` and `qdrant` with compose, then
`mvn -pl <module> spring-boot:run` per service (start `discovery-server` first).

Useful URLs: Eureka <http://localhost:8761>, Qdrant dashboard <http://localhost:6333/dashboard>,
metrics `/actuator/prometheus` on every service.

## Accounts and roles

- Anyone can **create an account** (role `USER`) on the sign-in page. The **administrator** (`ADMIN`) is created on first
  start from `ADMIN_USERNAME` / `ADMIN_PASSWORD` in `.env`.
- Login returns a signed **JWT** (HS256, 2 hours by default, secret in `JWT_SECRET`). The browser keeps it in
  `sessionStorage` and sends it as `Authorization: Bearer <token>`.
- The **gateway** verifies the token on every `/api/**` call (401 if missing, expired, tampered or signed with another
  algorithm) and enforces roles (403): only `ADMIN` can upload, delete, re-index, reconcile, inspect chunks and run the
  evaluation. `USER` can browse data, read the document list and use the assistant.
- Identity headers (`X-User-Name`, `X-User-Role`) are set by the gateway from the verified token; client-sent copies are discarded.
- Passwords: 8-72 characters, stored with BCrypt. Login errors do not reveal whether a username exists, and 5 failed
  attempts lock that username for 5 minutes.

## API (through the gateway, header `Authorization: Bearer <token>`)

| Method | Path | Who | Purpose |
|---|---|---|---|
| POST | `/api/auth/register` | public | Create a `USER` account |
| POST | `/api/auth/login` | public | Returns the JWT |
| GET | `/api/auth/me` | signed in | Current user and role |

Everything below needs a signed-in user; document changes, `reconcile`, `chunks`, `reindex` and `eval` need `ADMIN`.


| Method | Path | Purpose |
|---|---|---|
| GET | `/api/commodities`, `/api/commodities/{slug}` | Catalog |
| GET | `/api/commodities/{slug}/prices?from=&to=` | Price series with unit, currency, source, missing count |
| GET | `/api/commodities/{slug}/trade?year=&flow=` | Import/export flows |
| GET | `/api/commodities/compare?a=&b=&from=&to=` | Comparison with unit warnings |
| GET | `/api/countries` | Countries seen in trade data |
| POST | `/api/documents` (multipart) | Upload and index |
| GET / DELETE | `/api/documents`, `/api/documents/{docId}` | Manifest list / delete |
| GET | `/api/documents/reconcile` | Manifest vs Qdrant: drift and orphaned vectors |
| POST | `/api/documents/reindex?force=` | Re-embed stored documents with the configured model |
| GET | `/api/documents/{docId}/chunks?limit=20` | Stored chunks, for manual quality inspection |
| GET | `/api/rag/eval?mode=baseline\|full` | Golden-set evaluation (recall@k, MRR, refusal rate) |
| POST | `/api/rag/search` | Retrieval only (for debugging) |
| POST | `/api/ai/chat` | Ask the assistant |
| GET | `/api/ai/sessions/{id}` | Conversation history |

## Story 1 (static ingestion): task by task

| Task | Where | How to see it |
|---|---|---|
| 1. PDF ingestion | `ingest/DocumentExtractor`, `TextChunker`, `IngestionService` | `scripts/story1-demo.ps1` ingests `sample-docs/` (a PDF with a **table**, a PDF with **two columns**, three text files). `GET /api/documents/{docId}/chunks?limit=20` lists stored chunks for the manual quality check. Chunk size, overlap and embedding model are configurable (`app.rag.chunking.*`, `GEMINI_EMBEDDING_MODEL`). Every chunk has `doc_id, version, source, page, chunk_index, checksum` (+ commodity, category, country, publication_year). |
| 2. Update | `IngestionService.ingest` | Same file = `SKIPPED_UNCHANGED`. Changed file = new chunks are written first, then the old ones are deleted; a failure while embedding keeps the previous version (unit test `aFailureDuringIndexingLeavesThePreviousVersionIntact`). |
| 3. Delete | `IngestionService.delete`, `DELETE /api/documents/{docId}` | Removes the chunks by id, then sweeps by `doc_id`; an unknown id returns a clear message. `GET /api/documents/reconcile` reports leftover (orphan) vectors. |
| 4. Manifest and re-index | `ManifestStore`, `ReconciliationService`, `IngestionService.reindex` | Manifest = `GET /api/documents` (doc_id, checksum, version, timestamp, embedding model, chunk count, chunk ids). `scripts/reconcile.ps1` compares it with Qdrant (exit code 0 = zero drift). `POST /api/documents/reindex` re-embeds stored originals with the configured model. |

**Re-index with a different embedding model** (done and verified with `gemini-embedding-001` -> `gemini-embedding-2`):
1. In `.env` set `GEMINI_EMBEDDING_MODEL=<new model>` and `QDRANT_COLLECTION=<new collection name>`; `docker compose up -d rag-service`.
2. `.\scripts\reconcile.ps1` now reports drift (the new collection is empty), as it should.
3. `POST /api/documents/reindex` re-embeds every document whose manifest entry names another model.
4. `.\scripts\reconcile.ps1` -> zero drift. Search works on the new model.
5. **Re-tune `RAG_SIMILARITY_THRESHOLD`** with the evaluation below. Scores are model-specific.

## Evaluation (golden set)

`GET /api/rag/eval?mode=baseline|full` runs 26 questions (18 answerable from the sample documents, 8 out-of-scope)
from `rag-service/src/main/resources/eval/golden-set.json`; index the files in `sample-docs/` first.
It reports recall@k, MRR, the share of out-of-scope questions refused, and false refusals.

| Embedding model | Threshold | Mode | recall@k | MRR | out-of-scope refused | avg latency |
|---|---|---|---|---|---|---|
| gemini-embedding-001 | 0.55 | baseline | 1.0 | 1.0 | 8/8 | 1.0 s |
| gemini-embedding-2 | 0.55 | baseline | 1.0 | 1.0 | **4/8** | 1.2 s |
| gemini-embedding-2 | 0.66 | baseline | 1.0 | 1.0 | 8/8 | 1.2 s |
| gemini-embedding-2 | 0.66 | full (query expansion + rerank) | 1.0 | 0.972 | 8/8 | 3.4 s |

How the threshold was justified: with `gemini-embedding-2` the best score of out-of-scope questions reached 0.596 and
the lowest score of an answerable question was 0.735, so 0.55 let four off-topic questions through, and 0.66 (between
the two) refuses all of them. With `gemini-embedding-001` off-topic questions stayed below about 0.48.
Honest reading: on this small corpus, expansion + rerank did **not** improve retrieval (MRR 0.972 vs 1.0) and added
about 2 s; their value would have to be shown on a larger corpus. The golden set is small (26, not 50+) and has no
faithfulness metric yet.

## Tests

```powershell
mvn test
```
108 tests (commodity 7, rag 62, assistant 13, user 15, gateway 11): accounts and JWT (registration rules, duplicate usernames, no username enumeration, lockout, expired / tampered / alg-none / foreign-issuer tokens), gateway access rules (401, 403, spoofed identity headers),  REST and failure paths (H2, no Docker), chunker, upload validation,
PDF extraction on generated PDFs (table, **two columns**, corrupt file), query normalization (21 cases incl. a
ReDoS-style input), filters, fusion, rerank parsing, ingestion idempotency / atomic replacement / failure rollback /
delete / re-index / missing original, reconciliation drift and orphans, assistant orchestration (PII masking incl.
dates, prompt-injection containment, degraded mode, tool budget).

Integration checks against the real stack (Docker, Gemini, Qdrant) were done by hand with `scripts/story1-demo.ps1`,
`scripts/reconcile.ps1` and the endpoints above; they are not automated tests.

## Security notes

- Secrets only in `.env` (git-ignored); only `.env.example` is committed. No credential is bundled in the frontend.
- JWT verification and role checks at the gateway on `/api/**`; Eureka, Postgres and Qdrant are bound to localhost.
- The JWT secret must be at least 32 bytes: the gateway and user-service refuse to start otherwise.
- Uploads validated by extension, size and magic bytes; metadata values validated; file names restricted.
- Retrieval filters are parsed into a whitelisted object; raw strings never reach the vector store as filter syntax.
- Documents and conversation history are wrapped as data in the prompt; the system prompt forbids following them.
- E-mail, card (Luhn-checked) and phone numbers are masked before text reaches the model.
- Containers run as a non-root user.

## Known limitations (honest list)

- **Gemini free tier** has per-minute and daily quotas. Quota errors come back as HTTP 503 with a clear message; the
  evaluation throttles itself (`app.rag.eval-delay-ms`). Model names change over time: `gemini-2.5-flash` returned
  404 for the key used in development, so the default is the alias `gemini-flash-lite-latest` (override `GEMINI_MODEL`).
- Data is synthetic. No live World Bank / UN Comtrade importers.
- Vector search only: **no hybrid search** (Postgres `tsvector`), no parent-child chunking.
- PDF text is read in content-stream order; a PDF whose stream order does not follow the columns, and scanned PDFs
  (no OCR), will not extract cleanly.
- Rerank is done by the LLM instead of a Cohere/cross-encoder model. Average answer latency with expansion + rerank is
  about 3.4 s for retrieval alone, above a 2 s target.
- Accounts have two roles (USER, ADMIN) and there is no password reset, e-mail verification or token revocation (a token is valid until it expires); there is no per-organisation tenant isolation
  beyond metadata filters.
- No dynamic ingestion (web pages, webhook, file watcher) and no document version history (an update replaces the old
  chunks; `version` is a counter).
- Chat sessions are kept in memory (lost on restart). Chat answers are shown as plain text (no Markdown rendering).
- AES-256 encryption at rest is not configured (needs disk/volume-level encryption).