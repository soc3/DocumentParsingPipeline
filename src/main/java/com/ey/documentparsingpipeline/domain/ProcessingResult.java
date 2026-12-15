package com.ey.documentparsingpipeline.domain;

import com.ey.documentparsingpipeline.domain.DocumentEnums.*;

import java.util.List;
import java.util.Map;

public record ProcessingResult(DocumentType documentType, Sensitivity sensitivityLevel,
                               Map<String, FieldValue> extractedFields, List<String> validationErrors,
                               List<String> warnings, List<String> processingTrace, boolean llmUsed) {
}
