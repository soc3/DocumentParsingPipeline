package com.ey.documentparsingpipeline.extract;

import com.ey.documentparsingpipeline.domain.DocumentEnums.DocumentType;
import com.ey.documentparsingpipeline.domain.FieldValue;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class FieldExtractionService {
    @Value("${app.classification.eb-boards}")
    private List<String> boardNames = List.of();

    private static final Map<DocumentType, Map<String, ExtractionRule>> FIELD_RULES = Map.of(
            DocumentType.EB_BILL, orderedRules(
                    field("board_name", boardNameRule(.98)),
                    field("state", firstRule("(?i)\\b(Karnataka|Tamil Nadu|Maharashtra|Telangana)\\b", .95)),
                    field("consumer_number", firstRule("(?i)(?:consumer\\s*(?:no|number)|account\\s*no)\\s*[:#-]?\\s*([A-Z0-9/-]+)", .92)),
                    field("consumer_name", firstRule("(?im)consumer\\s*name\\s*[:=-]\\s*([^\\n]+)", .88)),
                    field("service_address", firstRule("(?im)(?:service\\s*)?address\\s*[:=-]\\s*([^\\n]+)", .85)),
                    field("billing_period_start", firstRule("(?i)billing period\\s*[:=-]\\s*(\\d{4}-\\d{2}-\\d{2})", .9)),
                    field("billing_period_end", firstRule("(?i)billing period\\s*[:=-]\\s*\\d{4}-\\d{2}-\\d{2}\\s*(?:to|-)\\s*(\\d{4}-\\d{2}-\\d{2})", .9)),
                    field("bill_date", firstRule("(?i)bill date\\s*[:=-]\\s*(\\d{4}-\\d{2}-\\d{2})", .85)),
                    field("due_date", firstRule("(?i)due date\\s*[:=-]\\s*(\\d{4}-\\d{2}-\\d{2})", .85)),
                    field("units_consumed_kwh", firstRule("(?i)(?:units consumed|consumption)\\s*[:=]?\\s*(\\d+(?:\\.\\d+)?)", .9)),
                    field("previous_reading", firstRule("(?i)previous reading\\s*[:=-]\\s*(\\d+(?:\\.\\d+)?)", .85)),
                    field("current_reading", firstRule("(?i)current reading\\s*[:=-]\\s*(\\d+(?:\\.\\d+)?)", .85)),
                    field("tariff_category", firstRule("(?i)\\b(LT[- ]?\\w+\\s*(?:Domestic|Commercial|Residential)?)\\b", .8)),
                    field("fixed_charges", firstRule(moneyRegex("fixed charges"), .85)),
                    field("energy_charges", firstRule(moneyRegex("energy charges"), .85)),
                    field("taxes", firstRule(moneyRegex("taxes"), .85)),
                    field("total_amount", firstRule("(?i)(?:total amount|amount payable|total)\\s*[:=]?\\s*(?:\\x{20B9}|Rs\\.?\\s*)?([\\d,]+(?:\\.\\d{1,2})?)", .88))),
            DocumentType.SALE_DEED, orderedRules(
                    field("document_number", firstRule("(?i)(?:document|deed)\\s*(?:no|number)\\s*[:#-]?\\s*([A-Z0-9/-]+)", .9)),
                    field("registration_date", firstRule("(?i)(?:registered on|registration date)\\s*[:#-]?\\s*(\\d{1,2}[-/]\\d{1,2}[-/]\\d{4}|\\d{4}-\\d{2}-\\d{2})", .85)),
                    field("sub_registrar_office", firstRule("(?i)(?:sub registrar office|SRO)\\s*[:#-]?\\s*([^\\n]+)", .85)),
                    field("seller", allRule("(?im)^seller\\s*[:=-]\\s*([^\\n]+)", .8)),
                    field("buyer", allRule("(?im)^buyer\\s*[:=-]\\s*([^\\n]+)", .8)),
                    field("seller_aadhaar", firstRule("(?im)seller\\s+aadhaar\\s*[:=-]\\s*([0-9 -]{12,})", .8)),
                    field("seller_pan", firstRule("(?im)seller\\s+pan\\s*[:=-]\\s*([A-Z]{5}[0-9]{4}[A-Z])", .8)),
                    field("buyer_aadhaar", firstRule("(?im)buyer\\s+aadhaar\\s*[:=-]\\s*([0-9 -]{12,})", .8)),
                    field("buyer_pan", firstRule("(?im)buyer\\s+pan\\s*[:=-]\\s*([A-Z]{5}[0-9]{4}[A-Z])", .8)),
                    field("seller_address", firstRule("(?im)seller\\s+address\\s*[:=-]\\s*([^\\n]+)", .75)),
                    field("buyer_address", firstRule("(?im)buyer\\s+address\\s*[:=-]\\s*([^\\n]+)", .75)),
                    field("seller_relationship", firstRule("(?im)seller\\s+relationship\\s*[:=-]\\s*([^\\n]+)", .75)),
                    field("buyer_relationship", firstRule("(?im)buyer\\s+relationship\\s*[:=-]\\s*([^\\n]+)", .75)),
                    field("seller_age", firstRule("(?im)seller\\s+age\\s*[:=-]\\s*(\\d{1,3})", .8)),
                    field("buyer_age", firstRule("(?im)buyer\\s+age\\s*[:=-]\\s*(\\d{1,3})", .8)),
                    field("property_description", firstRule("(?im)property description\\s*[:=-]\\s*([^\\n]+)", .75)),
                    field("north_boundary", firstRule("(?i)north\\s*[:=-]\\s*([^|\\n]+)", .8)),
                    field("south_boundary", firstRule("(?i)south\\s*[:=-]\\s*([^|\\n]+)", .8)),
                    field("east_boundary", firstRule("(?i)east\\s*[:=-]\\s*([^|\\n]+)", .8)),
                    field("west_boundary", firstRule("(?i)west\\s*[:=-]\\s*([^|\\n]+)", .8)),
                    field("sale_consideration", firstRule("(?i)(?:sale consideration|consideration amount)\\s*[:#-]?\\s*(?:\\x{20B9}|Rs\\.?\\s*)?([\\d,]+(?:\\.\\d{1,2})?)", .85)),
                    field("consideration_in_words", firstRule("(?i)amount in words\\s*[:=-]\\s*([^\\n]+)", .8)),
                    field("stamp_duty", firstRule(moneyRegex("stamp duty"), .85)),
                    field("registration_fee", firstRule(moneyRegex("registration fee"), .85)),
                    field("witnesses", allRule("(?im)^witness(?:es)?\\s*[:=-]\\s*([^\\n]+)", .8))),
            DocumentType.PUBLIC_NOTICE, orderedRules(
                    field("title", firstRule("(?im)^title\\s*[:#-]?\\s*(.+)$", .8)),
                    field("issuing_authority", firstRule("(?im)^(?:issuing authority|issued by)\\s*[:#-]?\\s*(.+)$", .8)),
                    field("date", firstRule("(?im)^date\\s*[:#-]?\\s*(.+)$", .8)),
                    field("reference_number", firstRule("(?i)(?:reference|notification|order)\\s*(?:no|number)\\s*[:#-]?\\s*([A-Z0-9/-]+)", .8)),
                    field("summary", firstRule("(?im)^summary\\s*[:#-]?\\s*(.+)$", .7))
            )
    );

    public Map<String, FieldValue> extract(ExtractedDocument document) {
        Map<String, FieldValue> fields = new LinkedHashMap<>();
        Map<String, ExtractionRule> rules = FIELD_RULES.get(document.type());
        if (rules != null) {
            for (Map.Entry<String, ExtractionRule> entry : rules.entrySet()) {
                ExtractionRule rule = entry.getValue();
                String value = switch (rule.type()) {
                    case FIRST -> first(document.text(), rule.pattern());
                    case ALL -> all(document.text(), rule.pattern());
                    case BOARD_NAME -> boardName(document.text());
                };
                put(fields, entry.getKey(), value, rule.confidence());
            }
        }
        if (document.type() == DocumentType.STRUCTURED_DATA) extractStructuredData(document.text(), fields);
        return fields;
    }

    private void extractStructuredData(String text, Map<String, FieldValue> fields) {
        String[] lines = text.split("\\R");
        if (lines.length < 2) return;
        String[] headers = lines[0].split("\\s*\\|\\s*");
        String[] values = lines[1].split("\\s*\\|\\s*");
        for (int index = 0; index < Math.min(headers.length, values.length); index++)
            put(fields, headers[index].trim(), values[index].trim(), .99);
    }

    private String all(String text, Pattern pattern) {
        Matcher matcher = pattern.matcher(text);
        List<String> values = new ArrayList<>();
        while (matcher.find()) values.add(matcher.group(1).trim());
        return values.isEmpty() ? null : String.join("; ", values);
    }

    private String boardName(String text) {
        return boardNames.stream()
                .filter(board -> text.toLowerCase(Locale.ROOT).contains(board.toLowerCase(Locale.ROOT)))
                .findFirst().orElse(null);
    }

    private String first(String text, Pattern pattern) {
        Matcher matcher = pattern.matcher(text);
        return matcher.find() ? matcher.group(1).trim() : null;
    }

    private void put(Map<String, FieldValue> fields, String fieldName, String value, double confidence) {
        if (value != null && !value.isBlank())
            fields.put(fieldName, new FieldValue(value, confidence, "deterministic"));
    }

    private enum RuleType { FIRST, ALL, BOARD_NAME }

    private record ExtractionRule(RuleType type, Pattern pattern, double confidence) {
    }

    private static ExtractionRule firstRule(String regex, double confidence) {
        return new ExtractionRule(RuleType.FIRST, Pattern.compile(regex), confidence);
    }

    private static ExtractionRule allRule(String regex, double confidence) {
        return new ExtractionRule(RuleType.ALL, Pattern.compile(regex), confidence);
    }

    private static ExtractionRule boardNameRule(double confidence) {
        return new ExtractionRule(RuleType.BOARD_NAME, null, confidence);
    }

    private static String moneyRegex(String label) {
        return "(?i)" + Pattern.quote(label) + "\\s*[:=-]\\s*(?:\\x{20B9}|Rs\\.?\\s*)?([\\d,]+(?:\\.\\d{1,2})?)";
    }

    private static Map.Entry<String, ExtractionRule> field(String name, ExtractionRule rule) {
        return Map.entry(name, rule);
    }

    @SafeVarargs
    private static Map<String, ExtractionRule> orderedRules(Map.Entry<String, ExtractionRule>... entries) {
        Map<String, ExtractionRule> rules = new LinkedHashMap<>();
        for (Map.Entry<String, ExtractionRule> entry : entries) rules.put(entry.getKey(), entry.getValue());
        return Collections.unmodifiableMap(rules);
    }
}
