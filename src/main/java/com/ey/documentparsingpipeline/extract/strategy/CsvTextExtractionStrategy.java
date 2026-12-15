package com.ey.documentparsingpipeline.extract.strategy;

import com.ey.documentparsingpipeline.constants.DocumentApiConstants;
import com.ey.documentparsingpipeline.extract.ExtractionOutput;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

@Component
public class CsvTextExtractionStrategy implements TextExtractionStrategy {
    @Override
    public boolean supports(String lowercaseFilename) {
        return lowercaseFilename.endsWith(DocumentApiConstants.CSV_EXTENSION);
    }

    @Override
    public ExtractionOutput extract(byte[] bytes) throws Exception {
        StringBuilder extractedText = new StringBuilder();
        CSVFormat csvFormat = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).build();
        try (CSVParser csvParser = CSVParser.parse(new String(bytes, StandardCharsets.UTF_8), csvFormat)) {
            extractedText.append(String.join(" | ", csvParser.getHeaderNames())).append('\n');
            for (CSVRecord csvRecord : csvParser)
                extractedText.append(String.join(" | ", csvRecord.toMap().values())).append('\n');
        }
        return new ExtractionOutput(extractedText.toString(), false);
    }
}
