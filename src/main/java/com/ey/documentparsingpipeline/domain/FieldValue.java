package com.ey.documentparsingpipeline.domain;

public record FieldValue(Object value, double confidence, String source) {
}
