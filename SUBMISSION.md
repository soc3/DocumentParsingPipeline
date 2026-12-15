# Submission notes

- Implementation: Spring Boot 3 / Java 21 document parsing service, local mock LLM provider, encrypted original storage
  and token vault, sensitivity-aware gateway, asynchronous processing, sample dataset, tests and design documentation.
- Completed: REST upload/status flow; digital PDF, scanned PDF/image, DOCX, CSV, XLSX and JSON text extraction; local
  document classification; baseline EB bill/sale deed/public notice extraction; PII patterns and context detection;
  AES-256-GCM token vault; default pseudonymized output; role-gated rehydration; gateway policy and final scan; mock
  structured provider; audit metadata; retention cleanup; Docker Compose; synthetic examples.
- Not completed: visual image redaction; multilingual OCR; local NER model; durable distributed queue; complete
  board-template registry; exhaustive all-row structured schema inference; production OIDC/KMS/Flyway; measured field
  accuracy and PII precision/recall.
- AI coding assistants: AI assistance was used to draft and review parts of the implementation and documentation. 
- Time spent: 10 hrs 
