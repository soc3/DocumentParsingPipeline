package com.ey.documentparsingpipeline.privacy;

import com.ey.documentparsingpipeline.domain.FieldValue;
import com.ey.documentparsingpipeline.persistence.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
public class RedactionService {
    private final PiiDetector detector;
    private final VaultRepository vault;
    private final int retentionDays;
    private final List<String> maskedTypes;

    public RedactionService(PiiDetector piiDetector, VaultRepository vaultRepository,
                            @Value("${app.retention.days:30}") int configuredRetentionDays,
                            @Value("${app.redaction.masked-types:PAN,AADHAAR,PHONE,PINCODE,IFSC,consumer_number}") List<String> maskedTypes) {
        detector = piiDetector;
        vault = vaultRepository;
        retentionDays = configuredRetentionDays;
        this.maskedTypes = maskedTypes;
    }

    @Transactional
    public RedactedDocument pseudonymizeDocument(UUID docId, String text, Map<String, FieldValue> fields,
                                                  List<PiiMatch> textMatches) {
        Map<String, Integer> counters = new HashMap<>();
        RedactedText redactedText = pseudonymizeText(docId, text, counters, textMatches);
        Map<String, FieldValue> redactedFields = pseudonymizeFields(docId, fields, counters);
        return new RedactedDocument(redactedText.text(), redactedFields,
                redactedText.count() + countSensitiveOrDetectedFieldMatches(fields));
    }

    private RedactedText pseudonymizeText(UUID docId, String text, Map<String, Integer> counters,
                                          List<PiiMatch> matches) {
        StringBuilder out = new StringBuilder();
        int cursor = 0;
        for (PiiMatch match : matches) {
            if (match.start() < cursor || match.start() < 0 || match.end() < match.start()
                    || match.end() > text.length() || match.token() == null || match.token().isBlank())
                throw new IllegalArgumentException("Invalid PII checkpoint span");
            out.append(text, cursor, match.start());
            String originalValue = text.substring(match.start(), match.end());
            saveVaultEntry(docId, match.token(), match.type(), originalValue);
            out.append(match.token());
            cursor = match.end();
            counters.merge(match.type(), 1, Integer::sum);
        }
        out.append(text.substring(cursor));
        return new RedactedText(out.toString(), matches.size());
    }

    private Map<String, FieldValue> pseudonymizeFields(UUID docId, Map<String, FieldValue> fields,
                                                       Map<String, Integer> counters) {
        Map<String, FieldValue> safeFields = new LinkedHashMap<>();
        for (var entry : fields.entrySet()) {
            FieldValue fieldValue = entry.getValue();
            String value = String.valueOf(fieldValue.value());
            String lowercaseFieldName = entry.getKey().toLowerCase(Locale.ROOT);
            boolean sensitive = List.of("consumer_number", "consumer_name", "service_address", "address", "name", "account", "survey", "seller", "buyer", "witnesses", "witness", "property_description", "pan", "aadhaar", "phone", "email", "account_holder", "customer_name").stream().anyMatch(lowercaseFieldName::contains);
            if (sensitive) {
                int tokenIndex = counters.merge("FIELD", 1, Integer::sum);
                String token = "<FIELD_" + tokenIndex + ">";
                saveVaultEntry(docId, token, entry.getKey(), value);
                safeFields.put(entry.getKey(), new FieldValue(token, fieldValue.confidence(), fieldValue.source()));
                continue;
            }
            StringBuilder redacted = new StringBuilder();
            int cursor = 0;
            for (DetectedPii detectedMatch : detector.detect(value)) {
                if (detectedMatch.start() < cursor) continue;
                redacted.append(value, cursor, detectedMatch.start());
                int tokenIndex = counters.merge(detectedMatch.type(), 1, Integer::sum);
                String token = "<" + detectedMatch.type() + "_" + tokenIndex + ">";
                saveVaultEntry(docId, token, detectedMatch.type(), detectedMatch.value());
                redacted.append(token);
                cursor = detectedMatch.end();
            }
            redacted.append(value.substring(cursor));
            safeFields.put(entry.getKey(), new FieldValue(redacted.toString(), fieldValue.confidence(), fieldValue.source()));
        }
        return safeFields;
    }

    private void saveVaultEntry(UUID documentId, String token, String fieldType, String value) {
        if (vault.findByDocumentIdAndToken(documentId, token).isEmpty()) {
            vault.save(new VaultEntry(documentId, token, fieldType, value,
                    Instant.now().plusSeconds(retentionDays * 86400L)));
        }
    }

    private int countSensitiveOrDetectedFieldMatches(Map<String, FieldValue> fields) {
        int count = 0;
        for (var entry : fields.entrySet()) {
            String lowercaseFieldName = entry.getKey().toLowerCase(Locale.ROOT);
            boolean sensitive = List.of("consumer_number", "consumer_name", "service_address", "address", "name", "account", "survey", "seller", "buyer", "witnesses", "witness", "property_description", "pan", "aadhaar", "phone", "email", "account_holder", "customer_name").stream().anyMatch(lowercaseFieldName::contains);
            count += sensitive ? 1 : detector.detect(String.valueOf(entry.getValue().value())).size();
        }
        return count;
    }

    public String sanitizeGenerated(String value) {
        StringBuilder out = new StringBuilder();
        int cursor = 0;
        for (DetectedPii match : detector.detect(value)) {
            if (match.start() < cursor) continue;
            out.append(value, cursor, match.start()).append("[REDACTED]");
            cursor = match.end();
        }
        out.append(value.substring(cursor));
        return out.toString();
    }

    @Transactional(readOnly = true)
    public String displayRedacted(UUID docId, String text) {
        String result = text;
        for (VaultEntry vaultEntry : vault.findByDocumentId(docId)) {
            if (vaultEntry.getExpiresAt().isAfter(Instant.now())) {
                String replacement = maskedTypes.stream().anyMatch(maskedType -> vaultEntry.getFieldType().toLowerCase(Locale.ROOT).contains(maskedType.toLowerCase(Locale.ROOT))) ? mask(vaultEntry.getOriginalValue(), vaultEntry.getFieldType()) : vaultEntry.getToken();
                result = result.replace(vaultEntry.getToken(), replacement);
            }
        }
        return result;
    }

    private String mask(String value, String type) {
        String digits = value.replaceAll("\\D", "");
        String last = digits.length() >= 4 ? digits.substring(digits.length() - 4) : digits;
        String lowercaseType = type.toLowerCase(Locale.ROOT);
        if (lowercaseType.contains("aadhaar")) return "XXXX-XXXX-" + last;
        if (lowercaseType.contains("pan")) return value.length() >= 5 ? "XXXXX" + value.substring(5, 9) + "X" : "XXXXXXXXXX";
        if (lowercaseType.contains("phone")) return "XXXXXX" + last;
        if (lowercaseType.contains("pincode")) return "XX" + last;
        if (lowercaseType.contains("ifsc")) return "XXXX0XXXXXX";
        return "XXXXXX" + last;
    }

    @Transactional(readOnly = true)
    public String rehydrate(UUID docId, String text) {
        String result = text;
        for (VaultEntry vaultEntry : vault.findByDocumentId(docId)) {
            if (vaultEntry.getExpiresAt().isAfter(Instant.now()))
                result = result.replace(vaultEntry.getToken(), vaultEntry.getOriginalValue());
        }
        return result;
    }

    private record RedactedText(String text, int count) {
    }

    public record RedactedDocument(String text, Map<String, FieldValue> fields, int count) {
    }
}
