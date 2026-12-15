package com.ey.documentparsingpipeline.persistence;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "vault_entries",
        indexes = @Index(name = "idx_vault_doc", columnList = "document_id"),
        uniqueConstraints = @UniqueConstraint(name = "uk_vault_document_token", columnNames = {"document_id", "token"}))
public class VaultEntry {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "document_id")
    private UUID documentId;
    private String token;
    private String fieldType;
    @Column(name = "original_value", columnDefinition = "TEXT")
    private String originalValue;
    private Instant expiresAt;

    protected VaultEntry() {
    }

    public VaultEntry(UUID documentId, String token, String fieldType, String originalValue, Instant expiresAt) {
        this.documentId = documentId;
        this.token = token;
        this.fieldType = fieldType;
        this.originalValue = originalValue;
        this.expiresAt = expiresAt;
    }

    public String getToken() {
        return token;
    }

    public String getFieldType() {
        return fieldType;
    }

    public String getOriginalValue() {
        return originalValue;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}
