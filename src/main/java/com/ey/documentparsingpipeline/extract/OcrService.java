package com.ey.documentparsingpipeline.extract;

import com.ey.documentparsingpipeline.constants.DocumentApiConstants;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

@Service
public class OcrService {
    public String extractPdfText(byte[] pdfBytes) throws Exception {
        try (PDDocument pdfDocument = Loader.loadPDF(pdfBytes)) {
            StringBuilder extractedText = new StringBuilder();
            PDFRenderer pdfRenderer = new PDFRenderer(pdfDocument);
            for (int pageIndex = 0; pageIndex < pdfDocument.getNumberOfPages(); pageIndex++) {
                BufferedImage pageImage = pdfRenderer.renderImageWithDPI(pageIndex, 250);
                Path temporaryImage = Files.createTempFile("doc-page-", DocumentApiConstants.PNG_EXTENSION);
                try {
                    ImageIO.write(pageImage, "png", temporaryImage.toFile());
                    extractedText.append(runTesseract(temporaryImage)).append('\n');
                } finally {
                    Files.deleteIfExists(temporaryImage);
                }
            }
            return extractedText.toString();
        }
    }

    public String extractImageText(byte[] imageBytes) throws Exception {
        Path temporaryImage = Files.createTempFile("doc-ocr-", DocumentApiConstants.PNG_EXTENSION);
        try {
            Files.write(temporaryImage, imageBytes);
            return runTesseract(temporaryImage);
        } finally {
            Files.deleteIfExists(temporaryImage);
        }
    }

    private String runTesseract(Path imagePath) throws Exception {
        for (int attempt = 0; attempt < 3; attempt++) {
            Path outputFile = Files.createTempFile("doc-ocr-output-", ".txt");
            Process tesseractProcess = null;
            try {
                tesseractProcess = new ProcessBuilder("tesseract", imagePath.toString(), "stdout", "-l", "eng")
                        .redirectErrorStream(true)
                        .redirectOutput(outputFile.toFile())
                        .start();
                if (!tesseractProcess.waitFor(90, TimeUnit.SECONDS)) {
                    tesseractProcess.destroyForcibly();
                    tesseractProcess.waitFor(5, TimeUnit.SECONDS);
                    throw new IllegalStateException("OCR timed out");
                }
                byte[] processOutput = Files.readAllBytes(outputFile);
                if (tesseractProcess.exitValue() == 0)
                    return new String(processOutput, StandardCharsets.UTF_8);
            } catch (InterruptedException exception) {
                // Do not leave a native OCR process running after its stage has been cancelled.
                if (tesseractProcess != null && tesseractProcess.isAlive()) tesseractProcess.destroyForcibly();
                Thread.currentThread().interrupt();
                throw new IllegalStateException("OCR interrupted", exception);
            } catch (Exception exception) {
                if (attempt == 2)
                    throw new IllegalStateException("OCR failed after retries; verify Tesseract and language packs", exception);
            } finally {
                if (tesseractProcess != null && tesseractProcess.isAlive()) tesseractProcess.destroyForcibly();
                Files.deleteIfExists(outputFile);
            }
            if (attempt < 2) {
                try {
                    Thread.sleep(100L * (1L << attempt));
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("OCR interrupted", exception);
                }
            }
        }
        throw new IllegalStateException("OCR failed after retries");
    }
}
