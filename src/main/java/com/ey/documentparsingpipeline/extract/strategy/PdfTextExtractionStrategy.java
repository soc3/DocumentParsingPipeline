package com.ey.documentparsingpipeline.extract.strategy;

import com.ey.documentparsingpipeline.constants.DocumentApiConstants;
import com.ey.documentparsingpipeline.extract.ExtractionOutput;
import com.ey.documentparsingpipeline.extract.OcrService;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

@Component
public class PdfTextExtractionStrategy implements TextExtractionStrategy {
    private final OcrService ocrService;

    public PdfTextExtractionStrategy(OcrService ocrService) {
        this.ocrService = ocrService;
    }

    @Override
    public boolean supports(String lowercaseFilename) {
        return lowercaseFilename.endsWith(DocumentApiConstants.PDF_EXTENSION);
    }

    @Override
    public ExtractionOutput extract(byte[] bytes) throws Exception {
        try (PDDocument pdfDocument = Loader.loadPDF(bytes)) {
            String extractedText = new PDFTextStripper().getText(pdfDocument);
            if (extractedText.isBlank())
                return new ExtractionOutput(ocrService.extractPdfText(bytes), true);
            return new ExtractionOutput(extractedText, false);
        }
    }
}
