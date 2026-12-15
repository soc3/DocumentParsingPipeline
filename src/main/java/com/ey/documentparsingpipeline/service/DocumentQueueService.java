package com.ey.documentparsingpipeline.service;

import com.ey.documentparsingpipeline.domain.DocumentEnums.ProcessingStage;
import com.ey.documentparsingpipeline.domain.DocumentEnums.Status;
import com.ey.documentparsingpipeline.persistence.DocumentRecord;
import com.ey.documentparsingpipeline.persistence.DocumentRepository;
import com.ey.documentparsingpipeline.persistence.DocumentStageExecution;
import com.ey.documentparsingpipeline.persistence.DocumentStageExecutionRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Service
public class DocumentQueueService {
    private final DocumentRepository documents;
    private final DocumentStageExecutionRepository stageExecutions;

    public DocumentQueueService(DocumentRepository documents,
                                DocumentStageExecutionRepository stageExecutions) {
        this.documents = documents;
        this.stageExecutions = stageExecutions;
    }

    @Transactional
    public List<DocumentRecord> claimBatch(int batchSize) {
        Instant now = Instant.now();
        List<DocumentRecord> ready = documents.findReadyForProcessing(
                Status.QUEUED, Status.PROCESS_FAILED, now, PageRequest.of(0, batchSize));
        for (DocumentRecord document : ready) {
            ensureStageRows(document.getId());
            document.claim();
        }
        return documents.saveAll(ready);
    }

    private void ensureStageRows(java.util.UUID documentId) {
        Set<ProcessingStage> existingStages = EnumSet.noneOf(ProcessingStage.class);
        stageExecutions.findByDocumentIdOrderById(documentId)
                .forEach(execution -> existingStages.add(execution.getStage()));
        List<DocumentStageExecution> missingStages = java.util.Arrays.stream(ProcessingStage.values())
                .filter(stage -> !existingStages.contains(stage))
                .map(stage -> new DocumentStageExecution(documentId, stage))
                .toList();
        if (!missingStages.isEmpty()) stageExecutions.saveAll(missingStages);
    }
}
