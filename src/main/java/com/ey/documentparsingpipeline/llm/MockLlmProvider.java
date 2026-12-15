package com.ey.documentparsingpipeline.llm;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Component
public class MockLlmProvider implements LlmProvider {
    @Override
    public String modelName() {
        return "mock-structured-v1";
    }

    @Override
    public boolean supportsRestrictedPseudonymizedDocuments() {
        return true;
    }

    @Override
    public LlmResponse complete(String safePrompt) {
        Map<String, String> extractedFields = new LinkedHashMap<>();
        extract(safePrompt, "property_type", "Property Type", extractedFields);
        extract(safePrompt, "land_use", "Land Use", extractedFields);
        extract(safePrompt, "road_access", "Road Access", extractedFields);
        extract(safePrompt, "consideration_in_words", "Consideration recorded in words", extractedFields);
        extract(safePrompt, "encumbrance_status", "Encumbrance Status", extractedFields);
        extract(safePrompt, "possession_terms", "Possession Terms", extractedFields);

        String fieldsJson = extractedFields.entrySet().stream()
                .map(entry -> "\"" + escapeJson(entry.getKey()) + "\":\"" + escapeJson(entry.getValue()) + "\"")
                .collect(Collectors.joining(","));
        String response = "{\"summary\":\"Mock provider extracted additional metadata from the redacted document\","
                + "\"fields\":{" + fieldsJson + "}}";
        return new LlmResponse(response, safePrompt.length() / 4, 18);
    }

    private void extract(String prompt, String outputName, String label, Map<String, String> extractedFields) {
        Pattern pattern = Pattern.compile("(?im)^\\s*" + Pattern.quote(label) + "\\s*:\\s*(.+?)\\s*$");
        Matcher matcher = pattern.matcher(prompt);
        if (matcher.find()) extractedFields.put(outputName, matcher.group(1).strip());
    }

    private String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\r", "\\r").replace("\n", "\\n");
    }
}
