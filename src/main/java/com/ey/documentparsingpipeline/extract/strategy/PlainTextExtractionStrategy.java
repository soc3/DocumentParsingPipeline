package com.ey.documentparsingpipeline.extract.strategy;

import com.ey.documentparsingpipeline.constants.DocumentApiConstants;
import com.ey.documentparsingpipeline.extract.ExtractionOutput;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

@Component
public class PlainTextExtractionStrategy implements TextExtractionStrategy {
    @Override
    public boolean supports(String lowercaseFilename) {
        return lowercaseFilename.endsWith(DocumentApiConstants.TXT_EXTENSION);
    }

    @Override
    public ExtractionOutput extract(byte[] bytes) {
        return new ExtractionOutput(new String(bytes, StandardCharsets.UTF_8), false);
    }
}
