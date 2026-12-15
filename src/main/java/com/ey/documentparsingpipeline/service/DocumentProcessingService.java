package com.ey.documentparsingpipeline.service;

import com.ey.documentparsingpipeline.domain.*;
import com.ey.documentparsingpipeline.domain.DocumentEnums.*;
import com.ey.documentparsingpipeline.extract.*;
import com.ey.documentparsingpipeline.extract.ExtractionOutput;
import com.ey.documentparsingpipeline.extract.strategy.TextExtractionService;
import com.ey.documentparsingpipeline.llm.LlmGateway;
import com.ey.documentparsingpipeline.persistence.DocumentRecord;
import com.ey.documentparsingpipeline.privacy.*;
import com.ey.documentparsingpipeline.validation.IndianNumberWords;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class DocumentProcessingService {
    private static final Logger logger = LogManager.getLogger(DocumentProcessingService.class);

    private final EncryptedFileStore files;
    private final TextExtractionService textExtractor;
    private final DocumentClassifier classifier;
    private final FieldExtractionService fieldExtractor;
    private final PiiDetector detector;
    private final RedactionService redactor;
    private final LlmGateway gateway;
    private final ObjectMapper mapper;
    private final PipelineMetrics metrics;
    private final DocumentCheckpointService checkpoints;
    private final DocumentStageStateService stageState;

    public DocumentProcessingService(EncryptedFileStore encryptedFileStore,
                                     TextExtractionService textExtractionService, DocumentClassifier documentClassifier,
                                     FieldExtractionService fieldExtractionService, PiiDetector piiDetector,
                                     RedactionService redactionService, LlmGateway llmGateway,
                                     ObjectMapper objectMapper, PipelineMetrics pipelineMetrics,
                                     DocumentCheckpointService documentCheckpointService,
                                     DocumentStageStateService documentStageStateService) {
        files = encryptedFileStore;
        textExtractor = textExtractionService;
        classifier = documentClassifier;
        fieldExtractor = fieldExtractionService;
        detector = piiDetector;
        redactor = redactionService;
        gateway = llmGateway;
        mapper = objectMapper;
        this.metrics = pipelineMetrics;
        checkpoints = documentCheckpointService;
        stageState = documentStageStateService;
    }

    public void process(DocumentRecord record) {
        ProcessingContext context = new ProcessingContext(record);
        long startedAt = System.nanoTime();
        try {
            if (record.getStatus() == Status.COMPLETED) {
                logger.info("Processing skipped: documentId={}, reason=already-completed", context.documentId);
                return;
            }
            logger.info("Processing started: documentId={}", context.documentId);
            processStages(context);
            logger.info("Document processing completed: documentId={}, status={}, llmUsed={}, durationMs={}",
                    context.documentId, Status.COMPLETED, context.llmUsed(),
                    (System.nanoTime() - startedAt) / 1_000_000);
            metrics.increment("documents.processed");
            metrics.add("pii.redactions", context.redaction.vaultEntries());
        } catch (Exception exception) {
            logger.error("Document processing failed: documentId={}, exceptionType={}, durationMs={}",
                    context.documentId, exception.getClass().getSimpleName(), (System.nanoTime() - startedAt) / 1_000_000);
            if (!(exception instanceof DocumentCheckpointService.StageFailureException)
                    && !(exception instanceof DocumentStageStateService.StageAttemptsExhaustedException)) {
                try {
                    stageState.failUnexpected(context.documentId, exception);
                } catch (Exception statusException) {
                    logger.error("Could not persist document failure state: documentId={}, exceptionType={}",
                            context.documentId, statusException.getClass().getSimpleName());
                }
            }
            metrics.increment("documents.failed");
        }
    }

    private void processStages(ProcessingContext context) throws Exception {
        extractText(context);
        classifyDocument(context);
        extractFields(context);
        detectPii(context);
        redactDocument(context);
        enrichWithLlm(context);
        validateDocument(context);
        persistResult(context);
    }

    private void extractText(ProcessingContext context) throws Exception {
        JavaType outputType = mapper.constructType(ExtractionOutput.class);
        context.extraction = checkpoints.runStage(context.documentId, ProcessingStage.TEXT_EXTRACTION,
                outputType, () -> {
                    byte[] bytes = files.read(context.documentId);
                    logger.info("Encrypted source read: documentId={}, bytes={}", context.documentId, bytes.length);
                    return textExtractor.extract(context.record.getOriginalFilename(), bytes);
                });
        context.rawText = context.extraction.text();
        logger.info("Text extraction ready: documentId={}, characters={}, ocrUsed={}",
                context.documentId, context.rawText.length(), context.extraction.ocrUsed());
    }

    private void classifyDocument(ProcessingContext context) throws Exception {
        JavaType outputType = mapper.constructType(ProcessingStageArtifacts.Classification.class);
        context.classification = checkpoints.runStage(context.documentId, ProcessingStage.CLASSIFICATION,
                outputType, () -> {
                    ExtractedDocument result = classifier.classify(context.record.getOriginalFilename(), context.rawText);
                    return new ProcessingStageArtifacts.Classification(result.type(), result.sensitivity(), result.trace());
                });
        context.classifiedDocument = new ExtractedDocument(context.classification.type(),
                context.classification.sensitivity(), context.rawText, Map.of(), context.classification.trace());
        logger.info("Classification ready: documentId={}, documentType={}, sensitivity={}",
                context.documentId, context.classification.type(), context.classification.sensitivity());
    }

    private void extractFields(ProcessingContext context) throws Exception {
        JavaType outputType = mapper.getTypeFactory().constructMapType(LinkedHashMap.class,
                String.class, FieldValue.class);
        context.extractedFields = checkpoints.runStage(context.documentId, ProcessingStage.FIELD_EXTRACTION,
                outputType, () -> {
                    Map<String, FieldValue> fields = fieldExtractor.extract(context.classifiedDocument);
                    if (context.extraction.ocrUsed()) {
                        fields.replaceAll((name, value) -> new FieldValue(
                                value.value(), value.confidence() * 0.9, "ocr_rule"));
                    }
                    return fields;
                });
        logger.info("Field extraction ready: documentId={}, fieldCount={}",
                context.documentId, context.extractedFields.size());
    }

    private void detectPii(ProcessingContext context) throws Exception {
        JavaType outputType = mapper.constructType(ProcessingStageArtifacts.Pii.class);
        context.pii = checkpoints.runStage(context.documentId, ProcessingStage.PII_DETECTION,
                outputType, () -> {
                    Map<String, Integer> tokenCounters = new HashMap<>();
                    List<PiiMatch> matches = detector.detect(context.rawText).stream()
                            .map(match -> {
                                int tokenNumber = tokenCounters.merge(match.type(), 1, Integer::sum);
                                String token = "<" + match.type() + "_" + tokenNumber + ">";
                                return new PiiMatch(match.type(), match.start(), match.end(), token);
                            })
                            .toList();
                    boolean sensitiveFields = context.extractedFields.keySet().stream().anyMatch(this::isSensitiveField);
                    return new ProcessingStageArtifacts.Pii(matches, sensitiveFields);
                });
        context.hasPii = !context.pii.matches().isEmpty() || context.pii.sensitiveFieldDetected();
        context.effectiveSensitivity = context.classification.sensitivity();
        if (context.classification.type() == DocumentType.STRUCTURED_DATA && context.hasPii)
            context.effectiveSensitivity = Sensitivity.CONFIDENTIAL;
        Map<String, Long> piiTypeCounts = context.pii.matches().stream().collect(Collectors.groupingBy(
                PiiMatch::type, TreeMap::new, Collectors.counting()));
        logger.info("PII scan ready: documentId={}, matchCount={}, matchTypes={}, sensitiveFieldDetected={}",
                context.documentId, context.pii.matches().size(), piiTypeCounts, context.pii.sensitiveFieldDetected());
    }

    private void redactDocument(ProcessingContext context) throws Exception {
        JavaType outputType = mapper.constructType(ProcessingStageArtifacts.Redaction.class);
        context.redaction = checkpoints.runStage(context.documentId, ProcessingStage.REDACTION,
                outputType, () -> {
                    RedactionService.RedactedDocument result = redactor.pseudonymizeDocument(
                            context.documentId, context.rawText, context.extractedFields, context.pii.matches());
                    return new ProcessingStageArtifacts.Redaction(result.text(), result.fields(), result.count());
                });
        logger.info("Redaction ready: documentId={}, textCharacters={}, fields={}, vaultEntries={}",
                context.documentId, context.redaction.redactedText().length(),
                context.redaction.safeFields().size(), context.redaction.vaultEntries());
    }

    private void enrichWithLlm(ProcessingContext context) throws Exception {
        JavaType outputType = mapper.constructType(ProcessingStageArtifacts.Llm.class);
        context.llm = checkpoints.runStage(context.documentId, ProcessingStage.LLM_ENRICHMENT,
                outputType, () -> {
                    boolean needed = needsEnrichment(context.classification.type(), context.extractedFields);
                    logger.info("LLM enrichment decision: documentId={}, needed={}, sensitivity={}, piiDetected={}",
                            context.documentId, needed, context.effectiveSensitivity, context.hasPii);
                    JsonNode response = null;
                    if (needed) {
                        String idempotencyKey = context.documentId + ":" + ProcessingStage.LLM_ENRICHMENT;
                        response = gateway.enrich(context.documentId, context.effectiveSensitivity,
                                context.redaction.redactedText(), context.hasPii, idempotencyKey).orElse(null);
                    }
                    return new ProcessingStageArtifacts.Llm(needed, response);
                });
    }

    private void validateDocument(ProcessingContext context) throws Exception {
        JavaType outputType = mapper.constructType(ProcessingStageArtifacts.Validation.class);
        context.validation = checkpoints.runStage(context.documentId, ProcessingStage.VALIDATION,
                outputType, () -> {
                    List<String> errors = new ArrayList<>();
                    List<String> warnings = new ArrayList<>();
                    validate(context.classification.type(), context.extractedFields, errors, warnings);
                    return new ProcessingStageArtifacts.Validation(errors, warnings);
                });
        logger.info("Validation ready: documentId={}, errors={}, warnings={}",
                context.documentId, context.validation.errors().size(), context.validation.warnings().size());
    }

    private void persistResult(ProcessingContext context) throws Exception {
        boolean llmUsed = context.llmUsed();
        Map<String, FieldValue> finalFields = new LinkedHashMap<>(context.redaction.safeFields());
        if (llmUsed) {
            JsonNode llmFields = context.llm.response().path("fields");
            if (llmFields.isObject()) {
                var entries = llmFields.fields();
                while (entries.hasNext()) {
                    Map.Entry<String, JsonNode> entry = entries.next();
                    JsonNode valueNode = entry.getValue();
                    if (!valueNode.isValueNode() || valueNode.isNull()) continue;
                    String fieldName = entry.getKey().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
                    String value = valueNode.asText();
                    if (!fieldName.isBlank() && !value.isBlank())
                        finalFields.putIfAbsent("llm_" + fieldName,
                                new FieldValue(redactor.sanitizeGenerated(value), 0.6, "llm"));
                }
            }
            String summary = context.llm.response().path("summary").asText("");
            if (!summary.isBlank())
                finalFields.put("llm_summary", new FieldValue(redactor.sanitizeGenerated(summary), 0.6, "llm"));
        }

        List<String> trace = new ArrayList<>(context.classification.trace());
        trace.add(context.extraction.ocrUsed() ? "ocr_text_extracted_in_trusted_zone" : "digital_text_extracted_in_trusted_zone");
        trace.add("pii_detection_completed; matches=" + context.pii.matches().size());
        trace.add("document_text_pseudonymized; vault_entries=" + context.redaction.vaultEntries());
        trace.add("extracted_fields_redacted_by_default");
        trace.add(llmUsed ? "llm_gateway_used:" + context.effectiveSensitivity
                : "llm_skipped_or_blocked_by_policy_or_not_needed");
        ProcessingResult result = new ProcessingResult(context.classification.type(), context.effectiveSensitivity,
                finalFields, context.validation.errors(), context.validation.warnings(), trace, llmUsed);

        JavaType outputType = mapper.constructType(ProcessingResult.class);
        ProcessingResult persistedResult = checkpoints.runStage(context.documentId, ProcessingStage.RESULT_PERSISTENCE,
                outputType, () -> result);
        String resultJson = mapper.writeValueAsString(persistedResult);
        stageState.completeDocument(context.documentId, resultJson);
        logger.info("Processing result persisted: documentId={}, resultCharacters={}",
                context.documentId, resultJson.length());
    }

    private static final class ProcessingContext {
        private final DocumentRecord record;
        private final UUID documentId;
        private ExtractionOutput extraction;
        private String rawText;
        private ProcessingStageArtifacts.Classification classification;
        private ExtractedDocument classifiedDocument;
        private Map<String, FieldValue> extractedFields;
        private ProcessingStageArtifacts.Pii pii;
        private boolean hasPii;
        private Sensitivity effectiveSensitivity;
        private ProcessingStageArtifacts.Redaction redaction;
        private ProcessingStageArtifacts.Llm llm;
        private ProcessingStageArtifacts.Validation validation;

        private ProcessingContext(DocumentRecord record) {
            this.record = record;
            this.documentId = record.getId();
        }

        private boolean llmUsed() {
            return llm != null && llm.response() != null;
        }
    }

    private boolean isSensitiveField(String fieldName) {
        String lowercaseFieldName = fieldName.toLowerCase(Locale.ROOT);
        return List.of("name", "address", "consumer_number", "seller", "buyer", "witness", "pan", "aadhaar", "phone", "email", "account", "survey").stream().anyMatch(lowercaseFieldName::contains);
    }

    private boolean needsEnrichment(DocumentType type, Map<String, FieldValue> fields) {
        if (type == DocumentType.STRUCTURED_DATA || type == DocumentType.UNKNOWN)
            return false;
        if (type == DocumentType.SALE_DEED) return !fields.containsKey("consideration_in_words");
        if (type == DocumentType.PUBLIC_NOTICE) return !fields.containsKey("summary");
        if (type == DocumentType.EB_BILL)
            return !fields.containsKey("units_consumed_kwh") || !fields.containsKey("total_amount");
        return false;
    }

    private double number(Map<String, FieldValue> fields, String key) {
        return Double.parseDouble(String.valueOf(fields.get(key).value()).replace(",", ""));
    }

    private void validate(DocumentType type, Map<String, FieldValue> fields, List<String> errors, List<String> warnings) {
        if (type == DocumentType.EB_BILL) {
            try {
                double units = number(fields, "units_consumed_kwh"), previous = number(fields, "previous_reading"), current = number(fields, "current_reading");
                if (units < 0) errors.add("units_consumed_kwh must be non-negative");
                if (Math.abs(units - (current - previous)) > 0.01)
                    errors.add("units_consumed_kwh does not equal current_reading - previous_reading");
            } catch (Exception ignored) {
                warnings.add("Consumption/readings validation skipped because one or more fields are missing");
            }
            try {
                double sum = number(fields, "fixed_charges") + number(fields, "energy_charges") + number(fields, "taxes"), total = number(fields, "total_amount");
                if (Math.abs(sum - total) > 0.01)
                    errors.add("total_amount does not equal fixed_charges + energy_charges + taxes");
            } catch (Exception ignored) {
                warnings.add("Bill component total validation skipped because one or more fields are missing");
            }
        }
        if (type == DocumentType.SALE_DEED) {
            if (!fields.containsKey("sale_consideration"))
                warnings.add("sale_consideration not found; manual review recommended");
            else if (fields.containsKey("consideration_in_words")) {
                try {
                    long figures = (long) Double.parseDouble(String.valueOf(fields.get("sale_consideration").value()).replace(",", ""));
                    var words = IndianNumberWords.parse(String.valueOf(fields.get("consideration_in_words").value()));
                    if (words.isPresent() && words.getAsLong() != figures)
                        errors.add("sale_consideration in words does not match figure amount");
                    else if (words.isEmpty()) warnings.add("Could not parse consideration amount in words");
                } catch (Exception exception) {
                    warnings.add("Could not validate consideration amount in words");
                }
            }
        }
        if (type == DocumentType.UNKNOWN) warnings.add("Unknown document type; restricted policy applied");
    }
}
