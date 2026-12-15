package com.ey.documentparsingpipeline.api;

import com.ey.documentparsingpipeline.constants.DocumentApiConstants;
import com.ey.documentparsingpipeline.domain.DocumentEnums.Status;
import com.ey.documentparsingpipeline.persistence.DocumentRecord;
import com.ey.documentparsingpipeline.persistence.DocumentRepository;
import com.ey.documentparsingpipeline.privacy.RedactionService;
import com.ey.documentparsingpipeline.service.DocumentStageStateService;
import com.ey.documentparsingpipeline.service.EncryptedFileStore;
import com.ey.documentparsingpipeline.service.PipelineMetrics;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.validation.constraints.NotNull;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.unit.DataSize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.*;

@RestController
@RequestMapping("/documents")
public class DocumentController {
    private static final Logger logger = LogManager.getLogger(DocumentController.class);

    private final DocumentRepository repository;
    private final EncryptedFileStore encryptedFileStore;
    private final ObjectMapper objectMapper;
    private final PipelineMetrics pipelineMetrics;
    private final DocumentStageStateService stageState;
    private final DataSize maxUploadSize;
    private final RedactionService redactionService;

    public DocumentController(
            DocumentRepository documentRepository,
            EncryptedFileStore encryptedFileStore,
            ObjectMapper objectMapper,
            RedactionService redactionService,
            PipelineMetrics pipelineMetrics,
            DocumentStageStateService stageState,
            @Value("${app.upload.max-size}") DataSize maxUploadSize) {
        this.repository = documentRepository;
        this.encryptedFileStore = encryptedFileStore;
        this.objectMapper = objectMapper;
        this.redactionService = redactionService;
        this.pipelineMetrics = pipelineMetrics;
        this.stageState = stageState;
        this.maxUploadSize = maxUploadSize;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> upload(@RequestPart("file") @NotNull MultipartFile file) {
        if (file.isEmpty()) return ResponseEntity.badRequest().body(Map.of("error", "File is empty"));

        String original = Objects.requireNonNullElse(file.getOriginalFilename(), "upload");
        String normalizedOriginal = original.replace('\\', '/');
        String originalFilename = normalizedOriginal.substring(normalizedOriginal.lastIndexOf('/') + 1);
        String lowercaseFilename = originalFilename.toLowerCase(Locale.ROOT);
        String extension = DocumentApiConstants.SUPPORTED_FILE_EXTENSIONS.stream()
                .filter(lowercaseFilename::endsWith)
                .findFirst()
                .orElse("");
        if (extension.isEmpty())
            return ResponseEntity.badRequest().body(Map.of("error", "Unsupported file extension"));

        if (file.getSize() > maxUploadSize.toBytes())
            return ResponseEntity.status(DocumentApiConstants.HTTP_STATUS_PAYLOAD_TOO_LARGE)
                    .body(Map.of("error", "Maximum upload size is " + maxUploadSize.toMegabytes() + "MB"));

        UUID documentId = UUID.randomUUID();
        DocumentRecord documentRecord = new DocumentRecord(documentId, originalFilename);
        try {
            logger.info("Upload received: documentId={}, bytes={}", documentId, file.getSize());
            encryptedFileStore.save(documentId, file.getBytes());
            logger.info("Encrypted file stored: documentId={}", documentId);
            repository.save(documentRecord);
            logger.info("Document queued: documentId={}, status={}", documentId, documentRecord.getStatus());
            pipelineMetrics.increment("documents.uploaded");
            return ResponseEntity.accepted().body(Map.of("document_id", documentId, "status", "QUEUED", "status_url", "/documents/" + documentId));
        } catch (Exception exception) {
            logger.error("Upload failed for document {} ({})", documentId, exception.getClass().getSimpleName());
            try {
                encryptedFileStore.delete(documentId);
                logger.info("Partial encrypted upload removed: documentId={}", documentId);
            } catch (Exception cleanupException) {
                logger.error("Could not remove stored file for failed upload {} ({})", documentId, cleanupException.getClass().getSimpleName());
            }
            documentRecord.markUploadFailed("Upload failed; inspect server-side correlation logs");
            try {
                repository.save(documentRecord);
                logger.info("Upload failure status persisted: documentId={}, status={}", documentId, Status.UPLOAD_FAILED);
            } catch (Exception persistenceException) {
                logger.error("Could not persist failed upload status for document {} ({})", documentId, persistenceException.getClass().getSimpleName());
            }
            return ResponseEntity.internalServerError().body(Map.of(
                    "document_id", documentId,
                    "status", "UPLOAD_FAILED",
                    "error", "Upload could not be accepted"));
        }
    }

    @GetMapping("/{documentId}")
    public ResponseEntity<?> get(@PathVariable UUID documentId, @RequestParam(defaultValue = "false") boolean rehydrate) {
        Optional<DocumentRecord> foundDocument = repository.findById(documentId);
        if (foundDocument.isEmpty()) return ResponseEntity.notFound().build();
        DocumentRecord documentRecord = foundDocument.get();
        Map<String, Object> responseBody = new LinkedHashMap<>();
        responseBody.put("document_id", documentRecord.getId());
        responseBody.put("filename", documentRecord.getOriginalFilename());
        responseBody.put("status", documentRecord.getStatus());
        responseBody.put("created_at", documentRecord.getCreatedAt());
        responseBody.put("current_stage", documentRecord.getCurrentStage());
        responseBody.put("stages", stageState.getStages(documentId).stream().map(stage -> {
            Map<String, Object> stageStatus = new LinkedHashMap<>();
            stageStatus.put("stage", stage.getStage());
            stageStatus.put("status", stage.getStatus());
            stageStatus.put("attempt_count", stage.getAttemptCount());
            stageStatus.put("started_at", stage.getStartedAt());
            stageStatus.put("completed_at", stage.getCompletedAt());
            stageStatus.put("next_retry_at", stage.getNextRetryAt());
            stageStatus.put("error", stage.getErrorMessage());
            return stageStatus;
        }).toList());
        if (documentRecord.getStatus() == Status.COMPLETED && documentRecord.getResultJson() != null) {
            try {
                JsonNode result = objectMapper.readTree(documentRecord.getResultJson());
                if (rehydrate) {
                    boolean canReadPii = SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
                            .anyMatch(authority -> authority.getAuthority().equals("ROLE_PII_READER"));
                    if (!canReadPii)
                        return ResponseEntity.status(DocumentApiConstants.HTTP_STATUS_FORBIDDEN).body(Map.of("error", "PII_READER role required"));
                    result = rehydrateTree(documentId, result);
                } else {
                    result = displayRedactedTree(documentId, result);
                }
                responseBody.put("result", result);
            } catch (Exception exception) {
                return ResponseEntity.internalServerError().body(Map.of("error", "Could not render document result"));
            }
        }
        if (documentRecord.getStatus() == Status.FAILED
                || documentRecord.getStatus() == Status.UPLOAD_FAILED
                || documentRecord.getStatus() == Status.PROCESS_FAILED)
            responseBody.put("error", documentRecord.getErrorMessage());
        return ResponseEntity.ok(responseBody);
    }

    private JsonNode displayRedactedTree(UUID documentId, JsonNode jsonNode) {
        if (jsonNode.isTextual())
            return objectMapper.getNodeFactory().textNode(redactionService.displayRedacted(documentId, jsonNode.asText()));
        if (jsonNode.isObject()) {
            ObjectNode objectCopy = objectMapper.createObjectNode();
            jsonNode.fields().forEachRemaining(entry -> objectCopy.set(entry.getKey(), displayRedactedTree(documentId, entry.getValue())));
            return objectCopy;
        }
        if (jsonNode.isArray()) {
            ArrayNode arrayCopy = objectMapper.createArrayNode();
            jsonNode.forEach(arrayValue -> arrayCopy.add(displayRedactedTree(documentId, arrayValue)));
            return arrayCopy;
        }
        return jsonNode;
    }

    private JsonNode rehydrateTree(UUID documentId, JsonNode jsonNode) {
        if (jsonNode.isTextual())
            return objectMapper.getNodeFactory().textNode(redactionService.rehydrate(documentId, jsonNode.asText()));
        if (jsonNode.isObject()) {
            ObjectNode objectCopy = objectMapper.createObjectNode();
            jsonNode.fields().forEachRemaining(entry -> objectCopy.set(entry.getKey(), rehydrateTree(documentId, entry.getValue())));
            return objectCopy;
        }
        if (jsonNode.isArray()) {
            ArrayNode arrayCopy = objectMapper.createArrayNode();
            jsonNode.forEach(arrayValue -> arrayCopy.add(rehydrateTree(documentId, arrayValue)));
            return arrayCopy;
        }
        return jsonNode;
    }
}
