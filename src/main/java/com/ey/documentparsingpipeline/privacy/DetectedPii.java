package com.ey.documentparsingpipeline.privacy;

public record DetectedPii(String value, String type, int start, int end) {
}
