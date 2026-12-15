package com.ey.documentparsingpipeline.llm;

import com.ey.documentparsingpipeline.domain.DocumentEnums.Sensitivity;
import com.ey.documentparsingpipeline.persistence.LlmAuditRepository;
import com.ey.documentparsingpipeline.privacy.PiiDetector;
import com.ey.documentparsingpipeline.service.PipelineMetrics;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LlmGatewayTest {
    @Test
    void neverSendsPiiToProvider() {
        LlmProvider provider = mock(LlmProvider.class);
        when(provider.modelName()).thenReturn("spy");
        LlmGateway gateway = new LlmGateway(provider, new PiiDetector(), mock(LlmAuditRepository.class), new ObjectMapper(), new PipelineMetrics(new SimpleMeterRegistry()));
        var result = gateway.enrich(UUID.randomUUID(), Sensitivity.PUBLIC, "PAN ABCDE1234F", true);
        assertTrue(result.isEmpty());
        verify(provider, never()).complete(anyString());
    }

    @Test
    void restrictedDocumentsNeverReachExternalProvider() {
        LlmProvider provider = mock(LlmProvider.class);
        when(provider.modelName()).thenReturn("spy");
        LlmGateway gateway = new LlmGateway(provider, new PiiDetector(), mock(LlmAuditRepository.class), new ObjectMapper(), new PipelineMetrics(new SimpleMeterRegistry()));
        assertTrue(gateway.enrich(UUID.randomUUID(), Sensitivity.RESTRICTED, "clean content", false).isEmpty());
        verify(provider, never()).complete(anyString());
    }

    @Test
    void finalScanBlocksSensitiveValueEvenWhenCallerSaysNoPii() {
        LlmProvider provider = mock(LlmProvider.class);
        when(provider.modelName()).thenReturn("spy");
        LlmGateway gateway = new LlmGateway(provider, new PiiDetector(), mock(LlmAuditRepository.class), new ObjectMapper(), new PipelineMetrics(new SimpleMeterRegistry()));
        assertTrue(gateway.enrich(UUID.randomUUID(), Sensitivity.INTERNAL, "PAN ABCDE1234F", false).isEmpty());
        verify(provider, never()).complete(anyString());
    }
}
