package com.ey.documentparsingpipeline.extract.strategy;

import com.ey.documentparsingpipeline.extract.ExtractionOutput;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

@Service
public class TextExtractionService {
    private final List<TextExtractionStrategy> strategies;

    public TextExtractionService(List<TextExtractionStrategy> strategies) {
        this.strategies = List.copyOf(strategies);
    }

    public ExtractionOutput extract(String filename, byte[] bytes) throws Exception {
        String lowercaseFilename = filename.toLowerCase(Locale.ROOT);
        TextExtractionStrategy strategy = strategies.stream()
                .filter(candidateStrategy -> candidateStrategy.supports(lowercaseFilename))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unsupported file type: " + filename));
        return strategy.extract(bytes);
    }
}
