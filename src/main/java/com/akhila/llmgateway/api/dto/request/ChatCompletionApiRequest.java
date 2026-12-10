package com.akhila.llmgateway.api.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;

public record ChatCompletionApiRequest(
                @NotBlank String model,
                @NotEmpty List<@NotNull @Valid Message> messages,
                @DecimalMin("0.0") @DecimalMax("2.0") Double temperature,
                @Positive @JsonProperty("max_tokens") Integer maxTokens,
                Boolean stream) {

        public record Message(
                        @NotNull Role role,
                        @NotBlank String content) {
        }

        public enum Role {
                system,
                user,
                assistant
        }
}