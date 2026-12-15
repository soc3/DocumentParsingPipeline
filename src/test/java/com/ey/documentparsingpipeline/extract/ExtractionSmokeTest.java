package com.ey.documentparsingpipeline.extract;

import org.junit.jupiter.api.Test;
import com.ey.documentparsingpipeline.domain.DocumentEnums.*;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;

class ExtractionSmokeTest {
    @Test
    void extractsSyntheticEbFields() {
        String text = "BESCOM Electricity Bill\nConsumer No: BES12345678\nUnits Consumed: 245\nTotal Amount: Rs 1234.00";
        DocumentClassifier classifier = new DocumentClassifier(
                List.of(".csv", ".xlsx", ".xls", ".json"),
                List.of("bescom"),
                List.of("sale deed", "consideration amount", "sub registrar", "vendor", "purchaser", "schedule of property"),
                List.of("government order", "notification", "circular", "tariff order", "guideline value"));
        ExtractedDocument extractedDocument = classifier.classify("sample.txt", text);
        var fields = new FieldExtractionService().extract(extractedDocument);
        assertEquals(DocumentType.EB_BILL, extractedDocument.type());
        assertEquals("245", fields.get("units_consumed_kwh").value());
        assertEquals("BES12345678", fields.get("consumer_number").value());
    }
}
