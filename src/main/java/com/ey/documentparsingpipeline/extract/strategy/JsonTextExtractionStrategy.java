package com.ey.documentparsingpipeline.extract.strategy;

import com.ey.documentparsingpipeline.constants.DocumentApiConstants;
import com.ey.documentparsingpipeline.extract.ExtractionOutput;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class JsonTextExtractionStrategy implements TextExtractionStrategy {
    private final ObjectMapper objectMapper;

    public JsonTextExtractionStrategy(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean supports(String lowercaseFilename) {
        return lowercaseFilename.endsWith(DocumentApiConstants.JSON_EXTENSION);
    }

    @Override
    public ExtractionOutput extract(byte[] bytes) throws Exception {
        JsonNode jsonNode = objectMapper.readTree(bytes);
        JsonNode firstRow = jsonNode.isArray()
                ? (jsonNode.size() > 0 ? jsonNode.get(0) : objectMapper.createObjectNode())
                : jsonNode;
        if (!firstRow.isObject())
            return new ExtractionOutput("json_value\n" + firstRow, false);

        List<String> keys = new ArrayList<>();
        List<String> values = new ArrayList<>();
        firstRow.fields().forEachRemaining(entry -> {
            keys.add(entry.getKey());
            values.add(entry.getValue().isValueNode() ? entry.getValue().asText() : entry.getValue().toString());
        });
        return new ExtractionOutput(String.join(" | ", keys) + "\n" + String.join(" | ", values), false);
    }
}
