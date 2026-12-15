package com.ey.documentparsingpipeline.service;

import com.ey.documentparsingpipeline.domain.DocumentEnums.DocumentType;
import com.ey.documentparsingpipeline.domain.DocumentEnums.Sensitivity;
import com.ey.documentparsingpipeline.domain.FieldValue;
import com.ey.documentparsingpipeline.privacy.PiiMatch;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

public final class ProcessingStageArtifacts {
    private ProcessingStageArtifacts() {
    }

    public record Classification(DocumentType type, Sensitivity sensitivity, List<String> trace) {
    }

    public record Pii(List<PiiMatch> matches, boolean sensitiveFieldDetected) {
    }

    public record Redaction(String redactedText, Map<String, FieldValue> safeFields, int vaultEntries) {
    }

    public record Llm(boolean enrichmentNeeded, JsonNode response, int policyVersion) {
    }

    public record Validation(List<String> errors, List<String> warnings) {
    }
}
