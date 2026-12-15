package com.ey.documentparsingpipeline.privacy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PiiDetectorTest {
    private final PiiDetector detector = new PiiDetector();

    @Test
    void detectsPanPhoneAndContextualConsumerNumber() {
        var found = detector.detect("PAN ABCDE1234F, phone 9876543210, Consumer No: BES12345678");
        assertTrue(found.stream().anyMatch(detectedMatch -> detectedMatch.type().equals("PAN")));
        assertTrue(found.stream().anyMatch(detectedMatch -> detectedMatch.type().equals("PHONE")));
        assertTrue(found.stream().anyMatch(detectedMatch -> detectedMatch.type().equals("CONTEXT_ID")));
    }

    @Test
    void rejectsInvalidAadhaarChecksum() {
        assertFalse(Verhoeff.isValid("123456789012"));
        assertFalse(detector.detect("ID 1234 5678 9012").stream().anyMatch(detectedMatch -> detectedMatch.type().equals("AADHAAR")));
    }

    @Test
    void detectsInvalidChecksumAadhaarWhenExplicitlyLabelled() {
        assertTrue(detector.detect("Aadhaar: 123456789012").stream().anyMatch(detectedMatch -> detectedMatch.type().equals("CONTEXT_ID")));
    }

    @Test
    void doesNotTreatOrdinaryNumbersAsAadhaar() {
        assertFalse(detector.detect("Invoice 20261213, amount 245").stream().anyMatch(detectedMatch -> detectedMatch.type().equals("AADHAAR")));
    }

    @Test
    void validatesVerhoeffKnownCheckDigit() {
        assertTrue(Verhoeff.isValid("236"));
    }
}
