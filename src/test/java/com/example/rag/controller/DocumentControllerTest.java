package com.example.rag.controller;

import com.example.rag.ingestion.DuplicateDocumentException;
import com.example.rag.ingestion.IngestionRunner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class DocumentControllerTest {

    @Mock
    private IngestionRunner ingestionRunner;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new DocumentController(ingestionRunner))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void ingest_returnsSuccessWithChunkCount() throws Exception {
        byte[] pdfBytes = "fake-pdf-content".getBytes();
        MockMultipartFile file = new MockMultipartFile(
                "file", "hr-policy.pdf", "application/pdf", pdfBytes);

        when(ingestionRunner.ingestFromBytes(eq(pdfBytes), eq("hr-policy.pdf"))).thenReturn(42);

        mockMvc.perform(multipart("/documents/ingest").file(file))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("success"))
                .andExpect(jsonPath("$.document").value("hr-policy.pdf"))
                .andExpect(jsonPath("$.chunksIngested").value(42));
    }

    @Test
    void ingest_usesCustomDocumentNameWhenProvided() throws Exception {
        byte[] pdfBytes = "fake-pdf-content".getBytes();
        MockMultipartFile file = new MockMultipartFile(
                "file", "upload.pdf", "application/pdf", pdfBytes);

        when(ingestionRunner.ingestFromBytes(eq(pdfBytes), eq("my-custom-name"))).thenReturn(10);

        mockMvc.perform(multipart("/documents/ingest")
                        .file(file)
                        .param("documentName", "my-custom-name"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.document").value("my-custom-name"))
                .andExpect(jsonPath("$.chunksIngested").value(10));
    }

    @Test
    void ingest_returns500WhenIngestionFails() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "bad.pdf", "application/pdf", "bad".getBytes());

        when(ingestionRunner.ingestFromBytes(any(), any()))
                .thenThrow(new RuntimeException("PDF parse error"));

        mockMvc.perform(multipart("/documents/ingest").file(file))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value("error"))
                .andExpect(jsonPath("$.message").value("Ingestion failed: PDF parse error"));
    }

    @Test
    void ingest_returns400ForEmptyFile() throws Exception {
        MockMultipartFile emptyFile = new MockMultipartFile(
                "file", "empty.pdf", "application/pdf", new byte[0]);

        mockMvc.perform(multipart("/documents/ingest").file(emptyFile))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("error"));
    }

    @Test
    void ingest_returns409ForDuplicateDocument() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "hr-policy.pdf", "application/pdf", "duplicate-content".getBytes());

        when(ingestionRunner.ingestFromBytes(any(), eq("hr-policy.pdf")))
                .thenThrow(new DuplicateDocumentException("hr-policy.pdf", "abc123deadbeef00"));

        mockMvc.perform(multipart("/documents/ingest").file(file))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value("duplicate"))
                .andExpect(jsonPath("$.document").value("hr-policy.pdf"));
    }
}
