package com.ey.documentparsingpipeline.extract.strategy;

import com.ey.documentparsingpipeline.constants.DocumentApiConstants;
import com.ey.documentparsingpipeline.extract.ExtractionOutput;
import org.apache.poi.ss.usermodel.*;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;

@Component
public class ExcelTextExtractionStrategy implements TextExtractionStrategy {
    @Override
    public boolean supports(String lowercaseFilename) {
        return lowercaseFilename.endsWith(DocumentApiConstants.XLSX_EXTENSION)
                || lowercaseFilename.endsWith(DocumentApiConstants.XLS_EXTENSION);
    }

    @Override
    public ExtractionOutput extract(byte[] bytes) throws Exception {
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            StringBuilder extractedText = new StringBuilder();
            DataFormatter formatter = new DataFormatter();
            for (Sheet sheet : workbook) {
                for (Row row : sheet) {
                    for (Cell cell : row)
                        extractedText.append(formatter.formatCellValue(cell)).append(" | ");
                    extractedText.append('\n');
                }
            }
            return new ExtractionOutput(extractedText.toString(), false);
        }
    }
}
