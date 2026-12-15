package com.ey.documentparsingpipeline.persistence;

import com.ey.documentparsingpipeline.domain.DocumentEnums.ProcessingStage;
import com.ey.documentparsingpipeline.domain.DocumentEnums.Status;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "documents", indexes = {
        @Index(name = "idx_document_status", columnList = "status"),
        @Index(name = "idx_document_queue", columnList = "status,created_at"),
        @Index(name = "idx_document_retry", columnList = "status,next_attempt_at,created_at")
})
public class DocumentRecord {
    @Id
    private UUID id;
    private String originalFilename;
    @Enumerated(EnumType.STRING)
    private Status status;
    @Column(columnDefinition = "TEXT")
    private String resultJson;
    @Column(columnDefinition = "TEXT")
    private String errorMessage;
    private Instant createdAt;
    private Instant updatedAt;
    @Enumerated(EnumType.STRING)
    private ProcessingStage currentStage;
    private Instant nextAttemptAt;

    protected DocumentRecord() {
    }

    public DocumentRecord(UUID id, String filename) {
        this.id = id;
        this.originalFilename = filename;
        this.status = Status.QUEUED;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
        this.nextAttemptAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public Status getStatus() {
        return status;
    }

    private void setStatus(Status status) {
        this.status = status;
        updatedAt = Instant.now();
    }

    public String getResultJson() {
        return resultJson;
    }

    private void setResultJson(String resultJson) {
        this.resultJson = resultJson;
        updatedAt = Instant.now();
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    private void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
        updatedAt = Instant.now();
    }

    public void markUploadFailed(String message) {
        setStatus(Status.UPLOAD_FAILED);
        setErrorMessage(message);
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public ProcessingStage getCurrentStage() {
        return currentStage;
    }

    public void claim() {
        this.status = Status.PROCESSING;
        this.nextAttemptAt = null;
        this.errorMessage = null;
        updatedAt = Instant.now();
    }

    public void setCurrentStage(ProcessingStage currentStage) {
        this.currentStage = currentStage;
        updatedAt = Instant.now();
    }

    public void completeProcessing(String resultJson) {
        setResultJson(resultJson);
        this.status = Status.COMPLETED;
        this.currentStage = null;
        this.nextAttemptAt = null;
        updatedAt = Instant.now();
    }

    public void failProcessing(ProcessingStage failedStage, String message, Instant nextAttemptAt) {
        this.status = Status.PROCESS_FAILED;
        this.currentStage = failedStage;
        this.errorMessage = message;
        this.nextAttemptAt = nextAttemptAt;
        updatedAt = Instant.now();
    }
}
