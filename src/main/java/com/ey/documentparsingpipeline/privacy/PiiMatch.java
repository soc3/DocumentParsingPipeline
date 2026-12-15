package com.ey.documentparsingpipeline.privacy;

/** A detected PII span with the token assigned for redaction. */
public record PiiMatch(String type, int start, int end, String token) {
}
