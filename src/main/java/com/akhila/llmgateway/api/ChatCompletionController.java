
package com.akhila.llmgateway.api;

import com.akhila.llmgateway.api.dto.request.ChatCompletionApiRequest;
import com.akhila.llmgateway.api.dto.response.ChatCompletionApiResponse;
import com.akhila.llmgateway.service.ChatCompletionService;
import jakarta.validation.Valid;
import java.util.Objects;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/chat")
public class ChatCompletionController {

    private final ChatCompletionService chatCompletionService;

    public ChatCompletionController(
            ChatCompletionService chatCompletionService) {
        this.chatCompletionService = Objects.requireNonNull(chatCompletionService);
    }

    @PostMapping("/completions")
    public ResponseEntity<ChatCompletionApiResponse> complete(
            @Valid @RequestBody ChatCompletionApiRequest request) {

        ChatCompletionApiResponse response = chatCompletionService.complete(request);

        return ResponseEntity.ok(response);
    }
}
