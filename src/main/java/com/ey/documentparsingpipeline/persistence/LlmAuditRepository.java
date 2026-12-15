package com.ey.documentparsingpipeline.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface LlmAuditRepository extends JpaRepository<LlmAudit, Long> {
    Optional<LlmAudit> findFirstByDocumentIdAndIdempotencyKeyAndPolicyDecisionAndOutcomeOrderByCreatedAtDesc(
            UUID documentId, String idempotencyKey, String policyDecision, String outcome);
}
