package com.ey.documentparsingpipeline.domain;

public final class DocumentEnums {
    private DocumentEnums() {
    }

    public enum DocumentType {EB_BILL, SALE_DEED, STRUCTURED_DATA, PUBLIC_NOTICE, UNKNOWN}

    public enum Sensitivity {PUBLIC, INTERNAL, CONFIDENTIAL, RESTRICTED}

    public enum Status {QUEUED, PROCESSING, COMPLETED, UPLOAD_FAILED, PROCESS_FAILED, FAILED}

    public enum ProcessingStage {
        TEXT_EXTRACTION,
        CLASSIFICATION,
        FIELD_EXTRACTION,
        PII_DETECTION,
        REDACTION,
        LLM_ENRICHMENT,
        VALIDATION,
        RESULT_PERSISTENCE
    }

    public enum StageStatus {PENDING, IN_PROGRESS, COMPLETED, FAILED}

}
