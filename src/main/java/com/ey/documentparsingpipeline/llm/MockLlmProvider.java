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
        String documentText = documentContent(safePrompt);
        Map<String, String> extractedFields = new LinkedHashMap<>();
        extract(safePrompt, "property_type", "Property Type", extractedFields);
        extract(safePrompt, "land_use", "Land Use", extractedFields);
        extract(safePrompt, "road_access", "Road Access", extractedFields);
        extract(safePrompt, "consideration_in_words", "Consideration recorded in words", extractedFields);
        extract(safePrompt, "encumbrance_status", "Encumbrance Status", extractedFields);
        extract(safePrompt, "possession_terms", "Possession Terms", extractedFields);
        extract(safePrompt, "units_consumed_kwh", "(?:Units Consumed|Consumption)", extractedFields);
        extract(safePrompt, "previous_reading", "Previous Reading", extractedFields);
        extract(safePrompt, "current_reading", "Current Reading", extractedFields);
        extract(safePrompt, "total_amount", "(?:Total Amount|Amount Payable|Total)", extractedFields);
        extract(safePrompt, "bill_date", "Bill Date", extractedFields);
        extract(safePrompt, "due_date", "Due Date", extractedFields);

        String fieldsJson = extractedFields.entrySet().stream()
                .map(entry -> "\"" + escapeJson(entry.getKey()) + "\":\"" + escapeJson(entry.getValue()) + "\"")
                .collect(Collectors.joining(","));
        String response = "{\"documentType\":\"" + classify(documentText) + "\","
                + "\"summary\":\"Mock provider extracted additional metadata from the redacted document\","
                + "\"fields\":{" + fieldsJson + "}}";
        return new LlmResponse(response, safePrompt.length() / 4, 18);
    }

    private String documentContent(String prompt) {
        int start = prompt.indexOf("<document>");
        int end = prompt.indexOf("</document>");
        if (start < 0 || end < start) return "";
        return prompt.substring(start + "<document>".length(), end);
    }

    private String classify(String text) {
        String lowercase = text.toLowerCase(java.util.Locale.ROOT);
        if (lowercase.contains("sale deed") || lowercase.contains("sub registrar")
                || lowercase.contains("consideration amount") || lowercase.contains("purchaser"))
            return "SALE_DEED";
        if (lowercase.contains("electricity bill") || lowercase.contains("units consumed")
                || lowercase.contains("consumption") || lowercase.contains("consumer no"))
            return "EB_BILL";
        if (lowercase.contains("government order") || lowercase.contains("notification")
                || lowercase.contains("tariff order") || lowercase.contains("public notice"))
            return "PUBLIC_NOTICE";
        return "UNKNOWN";
    }

    private void extract(String prompt, String outputName, String label, Map<String, String> extractedFields) {
        Pattern pattern = Pattern.compile("(?im)^\\s*(?:" + label + ")\\s*[:=]?\\s*([^\\r\\n]+?)\\s*$");
        Matcher matcher = pattern.matcher(prompt);
        if (matcher.find()) extractedFields.put(outputName, matcher.group(1).strip());
    }

    private String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\r", "\\r").replace("\n", "\\n");
    }
}
