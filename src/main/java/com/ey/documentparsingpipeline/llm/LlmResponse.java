package com.ey.documentparsingpipeline.llm;

public record LlmResponse(String json, int inputTokens, int outputTokens) {
}
