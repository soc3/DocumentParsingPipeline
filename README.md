# Privacy-Aware Document Parser (Spring Boot)

## SETUP & RUN INSTRUCTIONS

## Prerequisites

- Docker with the Docker Compose plugin (`docker compose`)
- OpenSSL, to generate the encryption key

The Compose setup builds the Java 21 application and installs Tesseract OCR in the container.

## Setup

From the repository root, create your local environment file:

```sh
cp .env.example .env
```

Edit `.env` and replace the example database and operator/admin passwords with local values. Generate a fresh
encryption key and set it as `VAULT_ENCRYPTION_KEY`:

```sh
openssl rand -base64 32
```

The key must be Base64 encoding of exactly 32 random bytes. Keep `.env` private; it is ignored by Git. For PowerShell,
use `Copy-Item .env.example .env` for the copy step.

## Run

Start PostgreSQL and the application from the repository root:

```sh
docker compose up --build
```

The API is available at `http://localhost:8080`. Check that it is ready:

```sh
curl http://localhost:8080/actuator/health
```

In Windows PowerShell, use `curl.exe` for the following API examples.

Upload a synthetic sample document using the operator account. Replace the example password with the value you set in
`.env`:

```sh
curl -u operator:operator-password -F "file=@samples/eb/bescom_bill_synthetic.pdf" http://localhost:8080/documents
```

The upload response includes a `document_id` and `status_url`. Poll that URL with the same credentials to view the
processing status and, when complete, the redacted result:

```sh
curl -u operator:operator-password http://localhost:8080/documents/<document-id>
```

To stop the services, press `Ctrl+C` and run `docker compose down`. PostgreSQL and uploaded document data are retained
in Docker volumes. To remove those volumes and their data as well, run `docker compose down --volumes`.

## Sample API requests and responses

All endpoints below use HTTP Basic authentication except the health check. The `operator` and `privacy-admin`
passwords are the values configured in `.env`. Use `curl.exe` instead of `curl` when running these commands in Windows
PowerShell.

### Health check

Request:

```sh
curl -i http://localhost:8080/actuator/health
```

Response (`200 OK`):

```json
{"status":"UP"}
```

### Upload a document

Send the document as a multipart form field named `file`:

```sh
curl -i -u operator:operator-password -F "file=@samples/eb/bescom_bill_synthetic.pdf" http://localhost:8080/documents
```

Response (`202 Accepted`):

```json
{
  "document_id": "123e4567-e89b-12d3-a456-426614174000",
  "status": "QUEUED",
  "status_url": "/documents/123e4567-e89b-12d3-a456-426614174000"
}
```

The ID above is an example. Use the `document_id` or `status_url` returned by your upload for subsequent requests.

### Check processing status and result

Poll the status URL until `status` is `COMPLETED`:

```sh
curl -u operator:operator-password http://localhost:8080/documents/123e4567-e89b-12d3-a456-426614174000
```

While processing, the response reports `status`, `current_stage`, and a `stages` array. On completion, it also includes
`result`. Example completed response excerpt (the actual response also includes the stage details and `processingTrace`;
extracted values and timestamps depend on the document):

```json
{
  "document_id": "123e4567-e89b-12d3-a456-426614174000",
  "filename": "bescom_bill_synthetic.pdf",
  "status": "COMPLETED",
  "created_at": "2026-12-15T10:30:00Z",
  "current_stage": null,
  "result": {
    "documentType": "EB_BILL",
    "sensitivityLevel": "CONFIDENTIAL",
    "extractedFields": {
      "board_name": {
        "value": "BESCOM",
        "confidence": 0.98,
        "source": "deterministic"
      },
      "units_consumed_kwh": {
        "value": "145",
        "confidence": 0.9,
        "source": "deterministic"
      },
      "consumer_number": {
        "value": "XXXXXX1234",
        "confidence": 0.92,
        "source": "deterministic"
      }
    },
    "validationErrors": [],
    "warnings": [],
    "llmUsed": false
  }
}
```

By default, sensitive values in the result are redacted or masked. To request rehydration, use the `privacy-admin`
account and set `rehydrate=true`:

```sh
curl -i -u privacy-admin:admin-password "http://localhost:8080/documents/123e4567-e89b-12d3-a456-426614174000?rehydrate=true"
```

An `operator` requesting rehydration receives `403 Forbidden`:

```json
{"error":"PII_READER role required"}
```

## Assumptions

- This Compose setup is intended for local development and demonstration. It uses PostgreSQL and a single application
  instance.
- Uploads use the multipart form field `file`, one of the supported file extensions (PDF, PNG, JPG/JPEG, DOCX, CSV,
  XLS/XLSX, JSON, or TXT), and the configured 25 MB upload limit.
- Classification uses local keyword rules and file extensions. Unknown document content is assigned the restricted
  sensitivity level.
- OCR uses Tesseract with the English language pack. The Compose image installs both.
- Compose uses the local mock LLM provider. The configured operator and privacy-admin accounts use HTTP Basic
  authentication, with passwords supplied through `.env`.

## Known limitations

- Classification and field extraction are baseline rules for EB bills, sale deeds, and public notices. They depend on
  configured keywords and common labels; unfamiliar layouts may be classified as unknown or produce incomplete fields.
- Structured CSV/XLSX extraction currently reads the header and first data row rather than processing the full table.
- OCR is English-only and scan quality affects extraction. The service does not modify uploaded files or produce
  visual redactions in PDFs/images; it returns structured results with sensitive values redacted by default.
- PII detection uses patterns and context rules, without a local NER model. Detection precision/recall and field
  extraction accuracy have not been measured, so results require review before consequential use.
- The mock LLM provider is for demonstration and does not provide production model enrichment. The sample has no
  production model provider configuration.
- Authentication is in-memory HTTP Basic auth rather than OIDC or another production identity provider. The original
  uploaded file is encrypted, but vault values, stage checkpoints, and LLM audit data are stored in PostgreSQL without
  application-level encryption.
- Processing uses a PostgreSQL-backed scheduled poller rather than a distributed queue. A crash can leave a document
  in `PROCESSING` until it is recovered operationally. Production deployment also needs further controls such as
  malware scanning, MIME validation, database migrations, and a retention policy for LLM audit records.

