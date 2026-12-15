# Submission notes

## Time spent

- 12 hours. (3 days, SUNDAY, MONDAY, TUESDAY)

## Completed

- Built a Spring Boot 3 / Java 21 document-processing service with REST upload and status endpoints, asynchronous processing, PostgreSQL-backed stage checkpoints, retries, and Docker Compose setup.
- Added text extraction for digital PDFs, scanned PDFs and images, DOCX, CSV, XLSX, JSON, and plain text. Included a synthetic dataset with three EB bills across multiple formats/states, three sale deeds, structured PII examples, and a public circular.
- Implemented local keyword-based classification and baseline deterministic extraction for EB bills, sale deeds, public notices, and structured files. Added an LLM fallback request for unknown classifications, low-confidence fields, and selected missing fields; the outgoing document content is redacted and scanned before provider invocation.
- Added pattern and context based PII detection, Aadhaar Verhoeff validation, reversible per-document pseudonymization tokens, an encrypted token vault, encrypted original-file storage, configurable retention cleanup, and role-gated rehydration.
- Added a single LLM gateway with sensitivity policy checks, prompt-injection framing, structured-response validation, retries, final PII scanning, and audit records for model, policy/task, redacted prompt, outcome, latency, and token counts. A provider interface and mock provider are included.
- Added validation rules, field confidence/source metadata, processing traces, metrics, README setup/API guidance, and design documentation covering data flow, threat model, DPDP considerations, trade-offs, and scaling approach.
- Included unit tests for PII detection, extraction, and gateway privacy blocking.

## Not completed or limited

- The only LLM provider is a mock; there is no live external or self-hosted model adapter. Its classification and extraction behavior is rule-based and does not demonstrate real model performance.
- Classification and field extraction are baseline keyword/regex rules. There is no versioned board-template registry, multilingual OCR, local NER model, or image-level redaction for signatures/photos.
- Structured-file extraction does not provide full all-row schema inference and column-level classification for arbitrary datasets.
- The implementation does not include a distributed queue, production OIDC, managed KMS, or database migration tooling.

## AI assistance

- AI coding assistance was used to write code blocks after providing the engineering design and logical coding instructions.
