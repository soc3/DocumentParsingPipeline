package com.ey.documentparsingpipeline.service;

import com.ey.documentparsingpipeline.persistence.DocumentRecord;
import jakarta.annotation.PreDestroy;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class DocumentProcessingWorker {
    private static final Logger logger = LogManager.getLogger(DocumentProcessingWorker.class);
    private static final int BATCH_SIZE = 5;
    private static final AtomicInteger THREAD_NUMBER = new AtomicInteger();

    private final DocumentQueueService queue;
    private final DocumentProcessingService processor;
    private final ExecutorService documentExecutor = Executors.newFixedThreadPool(BATCH_SIZE, task -> {
        Thread thread = new Thread(task);
        thread.setName("document-worker-" + THREAD_NUMBER.incrementAndGet());
        return thread;
    });

    public DocumentProcessingWorker(
            DocumentQueueService queue,
            DocumentProcessingService processor) {
        this.queue = queue;
        this.processor = processor;
    }

    @Scheduled(fixedDelayString = "${app.processing.poll-interval-ms:1000}")
    public void pollAndProcess() {
        List<DocumentRecord> batch = queue.claimBatch(BATCH_SIZE);
        if (batch.isEmpty()) return;
        logger.info("Claimed document batch: count={}", batch.size());

        List<Callable<Void>> tasks = new ArrayList<>(batch.size());
        for (DocumentRecord document : batch) {
            tasks.add(() -> {
                processor.process(document);
                return null;
            });
        }

        try {
            List<Future<Void>> futures = documentExecutor.invokeAll(tasks);
            for (Future<Void> future : futures) {
                try {
                    future.get();
                } catch (ExecutionException exception) {
                    Throwable cause = exception.getCause();
                    logger.error("Unexpected worker failure ({})",
                            cause == null ? exception.getClass().getSimpleName() : cause.getClass().getSimpleName());
                }
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            logger.warn("Document batch processing was interrupted");
        }
    }

    @PreDestroy
    public void shutdown() {
        documentExecutor.shutdown();
    }
}
