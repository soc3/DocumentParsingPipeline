package com.ey.documentparsingpipeline.service;

import com.ey.documentparsingpipeline.domain.DocumentEnums.ProcessingStage;
import com.ey.documentparsingpipeline.persistence.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class DocumentStageStateService {
    private final DocumentRepository documents;
    private final DocumentStageExecutionRepository executions;
    private final int maxAttempts;
    private final List<Long> retryDelaysSeconds;

    public DocumentStageStateService(
            DocumentRepository documentRepository,
            DocumentStageExecutionRepository stageExecutionRepository,
            @Value("${app.processing.max-attempts:4}") int maxAttempts,
            @Value("${app.processing.retry-delays-seconds:5,15,45,120}") List<Long> retryDelaysSeconds) {
        documents = documentRepository;
        executions = stageExecutionRepository;
        this.maxAttempts = Math.max(1, maxAttempts);
        this.retryDelaysSeconds = retryDelaysSeconds == null || retryDelaysSeconds.isEmpty()
                ? List.of(5L, 15L, 45L, 120L)
                : retryDelaysSeconds.stream().map(delay -> Math.max(0L, delay)).toList();
    }

    @Transactional
    public int startStage(UUID documentId, ProcessingStage stage) {
        DocumentRecord document = findDocument(documentId);
        DocumentStageExecution execution = executions.findByDocumentIdAndStage(documentId, stage)
                .orElseGet(() -> new DocumentStageExecution(documentId, stage));
        if (execution.getAttemptCount() >= maxAttempts) {
            String safeError = "Maximum stage attempts reached";
            execution.fail(safeError, null);
            document.failProcessing(stage, safeError, null);
            executions.save(execution);
            documents.save(document);
            return -1;
        }
        execution.start(Instant.now());
        document.setCurrentStage(stage);
        executions.save(execution);
        documents.save(document);
        return execution.getAttemptCount();
    }

    @Transactional
    public void completeStage(UUID documentId, ProcessingStage stage, String content) {
        DocumentRecord document = findDocument(documentId);
        DocumentStageExecution execution = executions.findByDocumentIdAndStage(documentId, stage)
                .orElseGet(() -> new DocumentStageExecution(documentId, stage));
        execution.complete(Instant.now());
        execution.setContent(content);
        executions.save(execution);
        document.setCurrentStage(nextStage(stage));
        documents.save(document);
    }

    @Transactional
    public void markCheckpointRecovered(UUID documentId, ProcessingStage stage) {
        DocumentRecord document = findDocument(documentId);
        DocumentStageExecution execution = executions.findByDocumentIdAndStage(documentId, stage)
                .orElseGet(() -> new DocumentStageExecution(documentId, stage));
        execution.complete(Instant.now());
        executions.save(execution);
        document.setCurrentStage(nextStage(stage));
        documents.save(document);
    }

    @Transactional
    public void failStage(UUID documentId, ProcessingStage stage, Exception exception) {
        DocumentRecord document = findDocument(documentId);
        DocumentStageExecution execution = executions.findByDocumentIdAndStage(documentId, stage)
                .orElseGet(() -> new DocumentStageExecution(documentId, stage));

        failStageState(document, execution, stage, exception);
    }

    @Transactional
    public void failUnexpected(UUID documentId, Exception exception) {
        DocumentRecord document = findDocument(documentId);
        ProcessingStage stage = document.getCurrentStage();
        if (stage == null) {
            stage = executions.findByDocumentIdOrderById(documentId).stream()
                    .filter(execution -> execution.getStatus() != com.ey.documentparsingpipeline.domain.DocumentEnums.StageStatus.COMPLETED)
                    .map(DocumentStageExecution::getStage)
                    .findFirst()
                    .orElse(ProcessingStage.RESULT_PERSISTENCE);
        }
        ProcessingStage selectedStage = stage;
        DocumentStageExecution execution = executions.findByDocumentIdAndStage(documentId, selectedStage)
                .orElseGet(() -> new DocumentStageExecution(documentId, selectedStage));
        failStageState(document, execution, selectedStage, exception);
    }

    private void failStageState(DocumentRecord document, DocumentStageExecution execution,
                                ProcessingStage stage, Exception exception) {

        Instant retryAt = null;
        if (execution.getAttemptCount() < maxAttempts) {
            int retryIndex = Math.min(Math.max(execution.getAttemptCount() - 1, 0), retryDelaysSeconds.size() - 1);
            retryAt = Instant.now().plusSeconds(retryDelaysSeconds.get(retryIndex));
        }
        String safeError = exception.getClass().getSimpleName() + ": stage failed";
        execution.fail(safeError, retryAt);
        document.failProcessing(stage, safeError, retryAt);
        executions.save(execution);
        documents.save(document);
    }

    @Transactional(readOnly = true)
    public List<DocumentStageExecution> getStages(UUID documentId) {
        return executions.findByDocumentIdOrderById(documentId);
    }

    @Transactional
    public void deleteStages(UUID documentId) {
        executions.deleteByDocumentId(documentId);
    }

    @Transactional
    public void deleteCheckpoint(UUID documentId, ProcessingStage stage) {
        executions.findByDocumentIdAndStage(documentId, stage)
                .ifPresent(execution -> {
                    execution.setContent(null);
                    execution.reset();
                    executions.save(execution);
                });
    }

    @Transactional
    public void completeDocument(UUID documentId, String resultJson) {
        DocumentRecord document = findDocument(documentId);
        document.completeProcessing(resultJson);
        documents.save(document);
    }

    private DocumentRecord findDocument(UUID documentId) {
        return documents.findById(documentId)
                .orElseThrow(() -> new IllegalStateException("Document no longer exists"));
    }

    private ProcessingStage nextStage(ProcessingStage stage) {
        int nextIndex = stage.ordinal() + 1;
        return nextIndex < ProcessingStage.values().length ? ProcessingStage.values()[nextIndex] : null;
    }

    public static class StageAttemptsExhaustedException extends IllegalStateException {
        public StageAttemptsExhaustedException(ProcessingStage stage) {
            super("Maximum attempts reached for stage " + stage);
        }
    }
}
