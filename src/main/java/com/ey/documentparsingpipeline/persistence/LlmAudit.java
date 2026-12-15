package com.ey.documentparsingpipeline.persistence;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "llm_audit", indexes = @Index(name = "idx_llm_audit_idempotency",
        columnList = "document_id,idempotency_key,policy_decision,outcome,created_at"))
public class LlmAudit {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private UUID documentId;
    private String idempotencyKey;
    private String model;
    private String policyDecision;
    @Column(name = "input_prompt", columnDefinition = "TEXT")
    private String inputPrompt;
    @Column(name = "llm_output", columnDefinition = "TEXT")
    private String llmOutput;
    private long latencyMs;
    private int inputTokens;
    private int outputTokens;
    private String outcome;
    private Instant createdAt;

    protected LlmAudit() {
    }

    public LlmAudit(UUID documentId, String idempotencyKey, String modelName, String policyDecision,
                    String inputPrompt, String llmOutput,
                    long latencyMillis, int inputTokenCount, int outputTokenCount, String outcome) {
        this.documentId = documentId;
        this.idempotencyKey = idempotencyKey;
        this.model = modelName;
        this.policyDecision = policyDecision;
        this.inputPrompt = inputPrompt;
        this.llmOutput = llmOutput;
        this.latencyMs = latencyMillis;
        this.inputTokens = inputTokenCount;
        this.outputTokens = outputTokenCount;
        this.outcome = outcome;
        createdAt = Instant.now();
    }

    public String getLlmOutput() { return llmOutput; }
}
