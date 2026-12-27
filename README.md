# Multi-Tenant Enterprise RAG and Legacy Data Connector

Companies (tenants) connect their own legacy data and ask questions in plain English.
Each answer cites its sources and uses only that tenant's data.

## Features
- JWT login, one tenant per user
- Connectors for PostgreSQL (JDBC) and CSV / fixed-width files
- Scheduled incremental sync with retries
- Text cleaning, basic PII masking, chunking and embeddings
- Hybrid search (vector + keyword) and cited answers
- Rate limit, daily quotas, query audit log and metrics

## Stack
Java 21, Spring Boot 4, Spring AI, PostgreSQL + pgvector, Flyway, Gemini API, Docker, Testcontainers

## Architecture

```mermaid
flowchart LR
  L[(Legacy DB)] --> C[Connector]
  F[CSV / fixed-width] --> C
  C --> I[Clean, mask, chunk, embed]
  I --> P[(PostgreSQL + pgvector)]
  U[User + JWT] --> A[Ask API]
  A --> S[Hybrid search]
  S --> P
  S --> G[Gemini]
  G --> R[Cited answer]
```

## Tenant isolation
1. The tenant ID comes only from the signed JWT.
2. Queries for tenant data filter by tenant ID.
3. PostgreSQL Row-Level Security on documents, chunks, jobs, audit and usage tables.
   The app logs in as a restricted role that cannot bypass it.

The `users` and `data_sources` tables do not use Row-Level Security.

## Run the demo
You need Docker and a free Gemini API key.

1. Copy `.env.example` to `.env` and set your values.
2. `docker compose --profile demo up -d --build`
3. Open http://localhost:8080/swagger-ui.html
4. Import `docs/postman_collection.json` into Postman and run the requests in order.

Use sample data only: text is sent to Google's API.

## Main APIs
| Method and path | Purpose |
|---|---|
| `POST /api/auth/register`, `/api/auth/login` | Create a tenant, get a token |
| `POST /api/data-sources` | Add a database source |
| `POST /api/data-sources/upload`, `/files` | Upload a file, add it as a source |
| `POST /api/data-sources/{id}/ingest` | Start ingestion |
| `PUT /api/data-sources/{id}/schedule` | Set a sync schedule |
| `GET /api/jobs/{id}` | Job status |
| `GET /api/search?q=` | Hybrid search |
| `POST /api/ask` | Cited answer |
| `GET /api/usage`, `/api/audit` | Usage and query history |

Example:

```json
POST /api/ask
{"question": "How are refunds handled?"}
```

## Evaluation
28 questions, 2 tenants, 8 short records each, real Gemini models.

| Measure | Result |
|---|---|
| Retrieval hit rate (top 5) | 20 / 20 |
| Answer contains expected fact | 20 / 20 |
| Unknown questions refused | 4 / 4 |
| Cross-tenant attacks blocked | 4 / 4 |

Top similarity was 0.69 to 0.82 for answerable questions and 0.45 to 0.61 for unknown ones.
This is a small, easy sample set, not a measure of real-world accuracy.

## Tests
`./mvnw test` needs Docker. It uses throwaway databases and a fake AI model.

## Use cases

- **Legacy data search:** ask questions in plain English about records held in an old database or in CSV and fixed-width exports.
- **SaaS knowledge assistant:** serve many client companies from one application while each sees only its own data.
- **Customer support:** find answers in past records, with citations to check them against the source.
- **Internal help desk:** let staff query policies and manuals without knowing where each file is.
- **Privacy-aware AI search:** mask personal data before it is sent to the embedding model.

