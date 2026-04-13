package com.satya.ai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
public class AiDocumentAnalyzerApplication {
    public static void main(String[] args) {
        SpringApplication.run(AiDocumentAnalyzerApplication.class, args);
    }
}
