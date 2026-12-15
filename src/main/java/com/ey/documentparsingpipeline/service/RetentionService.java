package com.ey.documentparsingpipeline.service;

import com.ey.documentparsingpipeline.persistence.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Component
public class RetentionService {
    private final DocumentRepository docs;
    private final VaultRepository vault;
    private final EncryptedFileStore files;
    private final DocumentStageStateService stages;
    private final int days;

    public RetentionService(DocumentRepository documentRepository, VaultRepository vaultRepository,
                            EncryptedFileStore encryptedFileStore, DocumentStageStateService stageStateService,
                            @Value("${app.retention.days:30}") int retentionDays) {
        docs = documentRepository;
        vault = vaultRepository;
        files = encryptedFileStore;
        stages = stageStateService;
        days = retentionDays;
    }

    @Scheduled(cron = "0 15 2 * * *")
    @Transactional
    public void purgeExpired() {
        Instant cutoff = Instant.now().minusSeconds(days * 86400L);
        for (DocumentRecord documentRecord : docs.findAll())
            if (documentRecord.getCreatedAt().isBefore(cutoff)) {
                try {
                    files.delete(documentRecord.getId());
                    vault.deleteByDocumentId(documentRecord.getId());
                    stages.deleteStages(documentRecord.getId());
                    docs.delete(documentRecord);
                } catch (Exception ignored) {/* retain metadata so failed deletion can be retried on the next sweep */}
            }
    }
}
