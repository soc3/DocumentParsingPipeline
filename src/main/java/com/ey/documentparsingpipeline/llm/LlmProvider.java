package com.ey.documentparsingpipeline.llm;

public interface LlmProvider {
    String modelName();

    LlmResponse complete(String safePrompt);

    /** Adapters should forward this key to providers that support idempotent requests. */
    default LlmResponse complete(String safePrompt, String idempotencyKey) {
        return complete(safePrompt);
    }

    /** Restricted documents may only be sent when the provider explicitly accepts pseudonymized input. */
    default boolean supportsRestrictedPseudonymizedDocuments() {
        return false;
    }
}
