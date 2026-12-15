package com.ey.documentparsingpipeline.persistence;

import com.ey.documentparsingpipeline.domain.DocumentEnums.ProcessingStage;
import com.ey.documentparsingpipeline.domain.DocumentEnums.StageStatus;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "document_stage_execution",
        uniqueConstraints = @UniqueConstraint(name = "uk_document_stage",
                columnNames = {"document_id", "stage"}),
        indexes = @Index(name = "idx_stage_execution_retry", columnList = "status,next_retry_at"))
public class DocumentStageExecution {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "document_id")
    private UUID documentId;
    @Enumerated(EnumType.STRING)
    private ProcessingStage stage;
    @Enumerated(EnumType.STRING)
    private StageStatus status;
    private int attemptCount;
    private Instant startedAt;
    private Instant completedAt;
    private Instant nextRetryAt;
    @Column(columnDefinition = "TEXT")
    private String errorMessage;
    @Column(columnDefinition = "TEXT")
    private String content;

    protected DocumentStageExecution() {
    }

    public DocumentStageExecution(UUID documentId, ProcessingStage stage) {
        this.documentId = documentId;
        this.stage = stage;
        this.status = StageStatus.PENDING;
    }

    public ProcessingStage getStage() { return stage; }
    public StageStatus getStatus() { return status; }
    public int getAttemptCount() { return attemptCount; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public Instant getNextRetryAt() { return nextRetryAt; }
    public String getErrorMessage() { return errorMessage; }
    @JsonIgnore
    public String getContent() { return content; }

    public void setContent(String content) {
        this.content = content;
    }

    public void start(Instant now) {
        status = StageStatus.IN_PROGRESS;
        attemptCount++;
        startedAt = now;
        completedAt = null;
        nextRetryAt = null;
        errorMessage = null;
    }

    public void complete(Instant now) {
        status = StageStatus.COMPLETED;
        completedAt = now;
        nextRetryAt = null;
        errorMessage = null;
    }

    public void fail(String message, Instant retryAt) {
        status = StageStatus.FAILED;
        errorMessage = message;
        nextRetryAt = retryAt;
    }

    public void reset() {
        status = StageStatus.PENDING;
        startedAt = null;
        completedAt = null;
        nextRetryAt = null;
        errorMessage = null;
    }

}
