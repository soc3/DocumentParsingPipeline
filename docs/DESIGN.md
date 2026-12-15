# Design and Security Review

## 1. Architecture

```mermaid
flowchart TD
    A[REST multipart upload] --> B[Encrypted original storage + document row]
    B --> C[QUEUED row in PostgreSQL]
    C --> D[Scheduled batch poller / row-locked claim]
    D --> E[Local classification]
    E --> F[Format extractor: PDF / OCR / Office / CSV / JSON]
    F --> G[PII detector: patterns + context]
    G --> H[Tokenization + AES-256-GCM vault]
    H --> I{Sensitivity policy}
    I -->|PUBLIC + PII - free| J[LLM Gateway: raw allowed]
    I -->|INTERNAL| K[LLM Gateway: redacted]
    I -->|CONFIDENTIAL| L[LLM Gateway: pseudonymized]
    I -->|RESTRICTED| M[Mock only if provider opts into pseudonymized input]
    J --> N[Final outgoing PII scan]
    K --> N
    L --> N
    N -->|clean| O[Provider interface / mock]
    N -->|match| P[Fail closed + audit]
    O --> Q[Structured response validation]
    M --> R[Deterministic output]
    Q --> S[Business validation + redacted JSON]
    R --> S
    S --> T[PostgreSQL + API]
    T --> U[Redacted GET by default]
    T --> V[Role-gated rehydration from vault]
```

The trusted zone includes ingestion, original storage, OCR, classification, extraction, PII detection, token vault and
output rehydration. Only the gateway can call a provider. The provider interface is intentionally injected into the
gateway only.

## 2. Data-flow and PII boundary

| Stage                          | Data present                                                            | External exposure                                 |
|--------------------------------|-------------------------------------------------------------------------|---------------------------------------------------|
| Upload / encrypted storage     | Original bytes, including PII                                           | None                                              |
| OCR / deterministic extraction | Raw text and extracted values                                           | None                                              |
| Classification                 | Raw text, local keyword decisions                                       | None                                              |
| Detection                      | Raw text and match spans                                                | None                                              |
| Redaction / vault              | Pseudonymized text; plaintext token-to-value mapping                    | None                                              |
| Gateway policy                 | Sensitivity and redacted/pseudonymized text                             | None until final scan                             |
| Final scan                     | Exact serialized prompt                                                 | Blocks if any supported sensitive pattern remains |
| Provider                       | PUBLIC raw only after clean scan; otherwise redacted/pseudonymized only | Controlled external boundary                      |
| Persistence / response         | Pseudonymized field values by default                                   | No raw PII in standard API response               |
| Rehydration                    | Original values read from the database in service memory                | Only `PII_READER` authorized response             |

Vault tokens are document-scoped (`document_id`, token, field type), stored as plaintext in `original_value`, and expire
after the configured retention interval. A token from one document is not resolved against another document. The
encryption key applies to source files; database encryption is a production follow-up.

## 3. Threat model

| Threat                                        | Mitigation in this implementation                                                                                | Remaining production work                                                            |
|-----------------------------------------------|------------------------------------------------------------------------------------------------------------------|--------------------------------------------------------------------------------------|
| Confidential text accidentally sent to an LLM | Single gateway; sensitivity policy; final scan immediately before provider; fail closed                          | Add NER and board-specific detectors; provider egress allow-list                     |
| PII missed by pattern                         | Pattern validation + context rules; force redaction on sensitive output fields; unknown documents are RESTRICTED | Locally hosted NER, review queue, red-team corpus, detector precision/recall         |
| Prompt injection in deed/circular             | Document content is delimited and described as untrusted data; structured output schema; no tool execution       | Stronger instruction/data separation and adversarial prompt-injection suite          |
| Vault/database theft                          | Original file blobs are encrypted; vault values and stage artifacts are plaintext                                | KMS/HSM envelope encryption, per-tenant keys, rotation, DB TDE and access monitoring |
| Unauthorized rehydration                      | Explicit `PII_READER` role check                                                                                 | OIDC, short-lived scoped authorization, dual control and access audit                |
| Sensitive logs and audit data                | Application logs omit document text and values; LLM audit stores full input prompt and provider output         | Restrict audit-table access, set retention, and assess database encryption           |
| Malicious upload / path traversal             | Extension allow-list, size cap, generated UUID storage key, normalized storage path                              | MIME sniffing, malware scanning, archive-bomb limits, sandboxed parsers              |
| Retention overrun                             | Scheduled purge removes document, encrypted file, vault rows and stage artifacts                                  | Define retention for full-prompt LLM audit rows, legal hold and erasure workflow     |
| Duplicate claim / worker crash                | PostgreSQL row locks prevent duplicate claims; per-stage status and result checkpoints support resume             | A crash can leave `PROCESSING` rows stuck; operator recovery and provider-specific idempotency support remain |

## 4. Classification, extraction and extensibility

Classification runs locally. Structured file extensions and the EB, sale deed and public notice keyword sets are
configured in `application.yml`. Unknown content is `RESTRICTED`, so uncertainty never increases external exposure.

Known document formats use deterministic extraction. The EB extractor supports common labels and board identifiers; a
new board can be added by updating the keyword list and adding a template for label aliases/regexes. The recommended
next step is a versioned YAML `BoardTemplate` registry with board ID, label synonyms, date formats, amount formats and
extraction regexes, avoiding branching logic in Java. New document types should implement a `DocumentExtractor` strategy
and register a classifier rule, leaving the orchestration and privacy pipeline unchanged.

Structured data is parsed without an LLM. Header/first-row values are extracted deterministically; sensitive field names
are redacted regardless of whether a detector recognizes the value. For production CSV/XLSX ingestion, process every
row, infer a schema, classify columns, and preserve the full tabular shape.

## 5. Reliability, scale and performance

The take-home implementation uses PostgreSQL status rows as a durable work queue. A scheduled poller claims up to five
oldest eligible rows under pessimistic locks, changes them to `PROCESSING`, then processes them in parallel on five worker
threads outside the claim transaction. Each stage has a status/attempt row, and its plaintext output is stored in
`document_stage_execution.content`, with one row per document and stage. A worker reloads completed outputs and starts at
the first missing stage. Failed stages retry with progressive backoff; stage timeouts are recorded for retry. Stage
status, retry metadata and checkpoint content share that same row. A process crash can leave a document in `PROCESSING`
until an operator resets its status. At ~1 million
documents/month, average arrival is ~0.39 documents/second (assuming 30 days); design for at least 10x peak and isolate
OCR-heavy jobs from cheap structured jobs. A production deployment would use API pods, encrypted object storage,
PostgreSQL metadata, an outbox, SQS/Kafka, independently autoscaled OCR/extraction workers, and a provider gateway pool
with rate limits/circuit breakers. Partition work by document ID; use idempotent state transitions and DLQ/replay.

For a 5-page scanned English document, a first estimate is 5–20 seconds OCR plus 0.2–2 seconds orchestration/extraction
on 4 vCPU. OCR resolution, skew, language packs and CPU are the dominant bottlenecks. Benchmark p50/p95/p99 with
representative synthetic scans; do not present estimates as measured SLOs.

LLM cost is zero for deterministic extraction and for the local mock provider. Restricted documents remain blocked for
providers that do not explicitly opt into pseudonymized input. Optional model cost is token-based:
`(input tokens × input price + output tokens × output price) / 1,000,000`. Enforce per-document token budgets and use
model enrichment only for fields that deterministic/OCR extraction cannot resolve.

## 6. DPDP and operational considerations

The design supports purpose limitation and minimisation by extracting only required fields and not sending confidential
raw content to a provider. Configurable retention and scheduled purge support storage limitation. Aadhaar detection
validates the Verhoeff checksum and redacts the value before any provider path; production should avoid retaining full
Aadhaar unless strictly necessary and must obtain legal review for applicable UIDAI requirements. The service is not a
legal compliance certification.

## 7. Trade-offs / next steps

1. Add dead-letter operations, administrative replay controls, and monitoring for exhausted stage retries.
2. Add Presidio/spaCy local NER, multilingual OCR, and a human review queue for low confidence.
3. Move board layouts to versioned YAML templates and add full-row structured parsing.
4. Add image-level redaction with OCR bounding boxes for signatures, photos and ID regions.
5. Add Flyway, KMS, OIDC, malware scanning, MIME sniffing, rate limiting and immutable audit storage.
6. Add end-to-end integration tests against every synthetic sample and report measured field accuracy / detector
   precision and recall.
