package com.ey.documentparsingpipeline.extract;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

import com.ey.documentparsingpipeline.validation.IndianNumberWords;

class SaleDeedExtractionTest {
    @Test
    void extractsSensitivePartiesAndValidatesIndianNumberWords() {
        String text = "SALE DEED\nSub Registrar Office: Bengaluru South\nSeller: Kiran Fiction\nBuyer: Meera Sample\nSeller Aadhaar: 123456789012\nSeller PAN: ABCDE1234F\nProperty Description: Survey No. 45/2, Plot 18, 1200 sq ft\nSale Consideration: Rs 45,00,000\nAmount in words: Forty Five Lakh Rupees Only\nWitness: Arjun Placeholder";
        var classifier = new DocumentClassifier(
                List.of(".csv", ".xlsx", ".xls", ".json"),
                List.of("BESCOM"),
                List.of("sale deed", "consideration amount", "sub registrar", "vendor", "purchaser", "schedule of property"),
                List.of("government order", "notification", "circular", "tariff order", "guideline value"));
        var doc = classifier.classify("deed.pdf", text);
        var fields = new FieldExtractionService().extract(doc);
        assertEquals("Kiran Fiction", fields.get("seller").value());
        assertEquals("Meera Sample", fields.get("buyer").value());
        assertEquals("123456789012", fields.get("seller_aadhaar").value());
        assertEquals(4_500_000L, IndianNumberWords.parse(String.valueOf(fields.get("consideration_in_words").value())).orElseThrow());
    }
}
