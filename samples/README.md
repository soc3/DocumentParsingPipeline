# Synthetic test fixtures

Every identity, consumer/account identifier, property, address, reference number and amount in this directory is
fabricated. None of these samples represents a real person or utility account.

- `eb/bescom_bill_synthetic.pdf`: digital Karnataka BESCOM-style bill.
- `eb/tangedco_bill_synthetic.pdf`: digital Tamil Nadu TANGEDCO-style bill.
- `eb/msedcl_scanned_noisy_synthetic.png`: rotated/noisy Maharashtra MSEDCL-style scan for OCR.
- `deeds/sale_deed_01_synthetic.pdf`, `deeds/sale_deed_02_synthetic.pdf`: fabricated deed-like documents.
- `deeds/sale_deed_llm_synthetic.pdf`: fabricated sale deed with PII and an unmapped consideration-in-words label; demonstrates redaction followed by mock LLM enrichment. Its result should contain `llmUsed: true` plus `llm_property_type`, `llm_land_use`, and other mock-extracted fields.
- `structured/pii_columns_synthetic.csv`: fake PII-like columns plus usage value.
- `structured/transactions_synthetic.json`: fake structured record.
- `public/government_circular_synthetic.pdf`: synthetic public notice.

The PAN-like and consumer-number strings are synthetic. Aadhaar-like values should be generated with invalid checksums
if added to future fixtures.
