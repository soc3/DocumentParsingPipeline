package com.ey.documentparsingpipeline;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class DocumentParsingPipelineApplication {
    public static void main(String[] args) {
        SpringApplication.run(DocumentParsingPipelineApplication.class, args);
    }
}
