package com.ey.documentparsingpipeline.persistence;

import com.ey.documentparsingpipeline.domain.DocumentEnums.ProcessingStage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DocumentStageExecutionRepository extends JpaRepository<DocumentStageExecution, Long> {
    Optional<DocumentStageExecution> findByDocumentIdAndStage(UUID documentId, ProcessingStage stage);

    List<DocumentStageExecution> findByDocumentIdOrderById(UUID documentId);

    void deleteByDocumentId(UUID documentId);
}
