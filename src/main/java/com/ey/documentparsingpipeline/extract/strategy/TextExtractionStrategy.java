package com.ey.documentparsingpipeline.extract.strategy;

import com.ey.documentparsingpipeline.extract.ExtractionOutput;

public interface TextExtractionStrategy {
    boolean supports(String lowercaseFilename);

    ExtractionOutput extract(byte[] bytes) throws Exception;
}
