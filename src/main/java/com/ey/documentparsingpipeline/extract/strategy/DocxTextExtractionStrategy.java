package com.ey.documentparsingpipeline.extract.strategy;

import com.ey.documentparsingpipeline.constants.DocumentApiConstants;
import com.ey.documentparsingpipeline.extract.ExtractionOutput;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;

@Component
public class DocxTextExtractionStrategy implements TextExtractionStrategy {
    @Override
    public boolean supports(String lowercaseFilename) {
        return lowercaseFilename.endsWith(DocumentApiConstants.DOCX_EXTENSION);
    }

    @Override
    public ExtractionOutput extract(byte[] bytes) throws Exception {
        try (XWPFDocument wordDocument = new XWPFDocument(new ByteArrayInputStream(bytes))) {
            StringBuilder extractedText = new StringBuilder();
            wordDocument.getParagraphs().forEach(paragraph -> extractedText.append(paragraph.getText()).append('\n'));
            wordDocument.getTables().forEach(table -> table.getRows().forEach(row ->
                    row.getTableCells().forEach(cell -> extractedText.append(cell.getText()).append(' '))));
            return new ExtractionOutput(extractedText.toString(), false);
        }
    }
}
