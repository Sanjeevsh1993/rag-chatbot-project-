package com.example.rag.controller;

import com.example.rag.model.ChatRequest;
import com.example.rag.model.ChatResponse;
import com.example.rag.service.ChatService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class ChatControllerTest {

    @Mock
    private ChatService chatService;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new ChatController(chatService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void ask_returnsAnswerWithSourcesAndChunkCount() throws Exception {
        ChatResponse response = new ChatResponse(
                "Employees are entitled to 20 days of annual leave.",
                List.of("hr-policy.pdf"), 3);

        when(chatService.chat(argThat((ChatRequest req) -> "What is the leave policy?".equals(req.getQuestion()))))
                .thenReturn(response);

        mockMvc.perform(post("/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChatRequest("What is the leave policy?"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("Employees are entitled to 20 days of annual leave."))
                .andExpect(jsonPath("$.sources[0]").value("hr-policy.pdf"))
                .andExpect(jsonPath("$.chunksUsed").value(3));
    }

    @Test
    void ask_returnsNoInfoWhenNoRelevantChunks() throws Exception {
        ChatResponse response = new ChatResponse(
                "I could not find relevant HR policy information.", List.of(), 0);

        when(chatService.chat(argThat((ChatRequest req) -> "Random irrelevant question".equals(req.getQuestion()))))
                .thenReturn(response);

        mockMvc.perform(post("/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChatRequest("Random irrelevant question"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chunksUsed").value(0))
                .andExpect(jsonPath("$.sources").isEmpty());
    }

    @Test
    void ask_withSessionIdThreadsSessionThroughToService() throws Exception {
        ChatResponse response = new ChatResponse(
                "Yes, you can carry forward up to 5 days.", List.of("hr-policy.pdf"), 2,
                "sess-abc", false, null);

        when(chatService.chat(argThat((ChatRequest req) ->
                "sess-abc".equals(req.getSessionId())
                && "Can I carry forward leave?".equals(req.getQuestion()))))
                .thenReturn(response);

        ChatRequest req = new ChatRequest("Can I carry forward leave?");
        req.setSessionId("sess-abc");

        mockMvc.perform(post("/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessionId").value("sess-abc"))
                .andExpect(jsonPath("$.queryRewritten").value(false));
    }
}
