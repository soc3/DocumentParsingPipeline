package com.ey.documentparsingpipeline.extract;

import com.ey.documentparsingpipeline.domain.DocumentEnums.*;

import java.util.List;
import java.util.Map;

public record ExtractedDocument(DocumentType type, Sensitivity sensitivity, String text, Map<String, Object> fields,
                                List<String> trace) {
}
