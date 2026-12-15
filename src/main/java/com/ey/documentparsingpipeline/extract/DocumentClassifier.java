package com.ey.documentparsingpipeline.extract;

import com.ey.documentparsingpipeline.domain.DocumentEnums.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class DocumentClassifier {
    private final List<String> structuredExtensions;
    private final List<String> ebKeywords;
    private final List<String> saleDeedKeywords;
    private final List<String> publicNoticeKeywords;

    public DocumentClassifier(
            @Value("${app.classification.structured-extensions}") List<String> structuredExtensions,
            @Value("${app.classification.eb-keywords}") List<String> ebKeywords,
            @Value("${app.classification.sale-deed-keywords}") List<String> saleDeedKeywords,
            @Value("${app.classification.public-notice-keywords}") List<String> publicNoticeKeywords) {
        this.structuredExtensions = structuredExtensions;
        this.ebKeywords = ebKeywords;
        this.saleDeedKeywords = saleDeedKeywords;
        this.publicNoticeKeywords = publicNoticeKeywords;
    }

    public ExtractedDocument classify(String filename, String text) {
        String lowercaseText = text.toLowerCase(Locale.ROOT);
        String lowercaseFilename = filename.toLowerCase(Locale.ROOT);
        if (structuredExtensions.stream().anyMatch(extension -> lowercaseFilename.endsWith(extension.toLowerCase(Locale.ROOT))))
            return new ExtractedDocument(DocumentType.STRUCTURED_DATA, Sensitivity.INTERNAL, text, Map.of(), List.of("classified_by_extension"));
        if (containsAny(lowercaseText, ebKeywords))
            return new ExtractedDocument(DocumentType.EB_BILL, Sensitivity.CONFIDENTIAL, text, Map.of(), List.of("classified_by_local_keywords"));
        if (containsAny(lowercaseText, saleDeedKeywords))
            return new ExtractedDocument(DocumentType.SALE_DEED, Sensitivity.RESTRICTED, text, Map.of(), List.of("classified_by_local_keywords"));
        if (containsAny(lowercaseText, publicNoticeKeywords))
            return new ExtractedDocument(DocumentType.PUBLIC_NOTICE, Sensitivity.PUBLIC, text, Map.of(), List.of("public_notice_candidate_requires_pii_scan"));
        return new ExtractedDocument(DocumentType.UNKNOWN, Sensitivity.RESTRICTED, text, Map.of(), List.of("unknown_defaults_to_restricted"));
    }

    private boolean containsAny(String text, List<String> terms) {
        return terms.stream().anyMatch(term -> text.contains(term.toLowerCase(Locale.ROOT)));
    }
}
