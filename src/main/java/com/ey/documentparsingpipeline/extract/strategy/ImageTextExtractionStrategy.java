package com.ey.documentparsingpipeline.extract.strategy;

import com.ey.documentparsingpipeline.constants.DocumentApiConstants;
import com.ey.documentparsingpipeline.extract.ExtractionOutput;
import com.ey.documentparsingpipeline.extract.OcrService;
import org.springframework.stereotype.Component;

@Component
public class ImageTextExtractionStrategy implements TextExtractionStrategy {
    private final OcrService ocrService;

    public ImageTextExtractionStrategy(OcrService ocrService) {
        this.ocrService = ocrService;
    }

    @Override
    public boolean supports(String lowercaseFilename) {
        return lowercaseFilename.endsWith(DocumentApiConstants.PNG_EXTENSION)
                || lowercaseFilename.endsWith(DocumentApiConstants.JPG_EXTENSION)
                || lowercaseFilename.endsWith(DocumentApiConstants.JPEG_EXTENSION);
    }

    @Override
    public ExtractionOutput extract(byte[] bytes) throws Exception {
        return new ExtractionOutput(ocrService.extractImageText(bytes), true);
    }
}
