package com.example.rag.ingestion;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;

/**
 * Extracts raw text from a PDF document.
 * Supports loading from a file-system path or from raw bytes (multipart upload).
 */
@Service
public class PdfLoaderService {

    /**
     * Load PDF from an absolute file path.
     */
    public String load(String filePath) throws IOException {
        try (PDDocument document = PDDocument.load(new File(filePath))) {
            PDFTextStripper stripper = new PDFTextStripper();
            return stripper.getText(document);
        }
    }

    /**
     * Load PDF from a byte array (e.g. from a multipart HTTP upload).
     */
    public String loadFromBytes(byte[] pdfBytes) throws IOException {
        try (PDDocument document = PDDocument.load(pdfBytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            return stripper.getText(document);
        }
    }
}
