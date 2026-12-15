package com.ey.documentparsingpipeline.service;

import com.ey.documentparsingpipeline.domain.DocumentEnums.ProcessingStage;
import com.ey.documentparsingpipeline.domain.DocumentEnums.StageStatus;
import com.ey.documentparsingpipeline.persistence.DocumentStageExecution;
import com.ey.documentparsingpipeline.persistence.DocumentStageExecutionRepository;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class DocumentCheckpointService {
    private static final Logger logger = LogManager.getLogger(DocumentCheckpointService.class);
    private static final AtomicInteger THREAD_NUMBER = new AtomicInteger();

    private final DocumentStageExecutionRepository executions;
    private final DocumentStageStateService stageState;
    private final ObjectMapper mapper;
    private final ExecutorService stageExecutor = Executors.newFixedThreadPool(5, task -> {
        Thread thread = new Thread(task);
        thread.setName("document-stage-" + THREAD_NUMBER.incrementAndGet());
        return thread;
    });
    private final long stageTimeoutMs;

    public DocumentCheckpointService(DocumentStageExecutionRepository stageExecutionRepository,
                                     DocumentStageStateService stageStateService,
                                     ObjectMapper objectMapper,
                                     @org.springframework.beans.factory.annotation.Value("${app.processing.stage-timeout-ms:900000}")
                                     long stageTimeoutMs) {
        executions = stageExecutionRepository;
        stageState = stageStateService;
        mapper = objectMapper;
        this.stageTimeoutMs = Math.max(1L, stageTimeoutMs);
    }

    public <T> T runStage(UUID documentId, ProcessingStage stage, JavaType outputType,
                          StageWork<T> work) throws Exception {
        Optional<DocumentStageExecution> stored = executions.findByDocumentIdAndStage(documentId, stage)
                .filter(execution -> execution.getStatus() == StageStatus.COMPLETED);
        if (stored.isPresent()) {
            T restoredOutput = null;
            boolean artifactDecoded = false;
            try {
                String serializedOutput = stored.get().getContent();
                restoredOutput = mapper.readValue(serializedOutput, outputType);
                artifactDecoded = true;
            } catch (Exception corruptArtifact) {
                logger.warn("Invalid stage checkpoint; recomputing: documentId={}, stage={}, errorType={}",
                        documentId, stage, corruptArtifact.getClass().getSimpleName());
                stageState.deleteCheckpoint(documentId, stage);
            }
            if (artifactDecoded) {
                stageState.markCheckpointRecovered(documentId, stage);
                logger.info("Processing stage resumed from checkpoint: documentId={}, stage={}",
                        documentId, stage);
                return restoredOutput;
            }
        }

        int attempt = stageState.startStage(documentId, stage);
        if (attempt < 0) throw new DocumentStageStateService.StageAttemptsExhaustedException(stage);
        logger.info("Processing stage started: documentId={}, stage={}, attempt={}", documentId, stage, attempt);
        boolean interrupted = false;
        try {
            T output = executeWithTimeout(work);
            String serializedOutput = mapper.writeValueAsString(output);
            stageState.completeStage(documentId, stage, serializedOutput);
            logger.info("Processing stage checkpointed: documentId={}, stage={}, outputCharacters={}",
                    documentId, stage, serializedOutput.length());
            return output;
        } catch (Exception exception) {
            interrupted = exception instanceof InterruptedException;
            if (exception instanceof TimeoutException) {
                logger.warn("Processing stage timed out: documentId={}, stage={}, timeoutMs={}",
                        documentId, stage, stageTimeoutMs);
            }
            stageState.failStage(documentId, stage, exception);
            logger.error("Processing stage failed: documentId={}, stage={}, exceptionType={}",
                    documentId, stage, exception.getClass().getSimpleName());
            if (interrupted) Thread.currentThread().interrupt();
            throw new StageFailureException(stage, exception);
        }
    }

    private <T> T executeWithTimeout(StageWork<T> work) throws Exception {
        Future<T> task = stageExecutor.submit(work::run);
        try {
            return task.get(stageTimeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException timeout) {
            task.cancel(true);
            throw timeout;
        } catch (InterruptedException interrupted) {
            task.cancel(true);
            throw interrupted;
        } catch (ExecutionException executionException) {
            Throwable cause = executionException.getCause();
            if (cause instanceof Exception exception) throw exception;
            if (cause instanceof Error error) throw error;
            throw new IllegalStateException("Stage work failed", cause);
        }
    }

    @PreDestroy
    public void shutdown() {
        stageExecutor.shutdownNow();
    }

    @FunctionalInterface
    public interface StageWork<T> {
        T run() throws Exception;
    }

    public static class StageFailureException extends RuntimeException {
        public StageFailureException(ProcessingStage stage, Throwable cause) {
            super("Processing failed at stage " + stage, cause);
        }
    }
}
