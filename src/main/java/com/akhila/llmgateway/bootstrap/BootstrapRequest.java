package com.akhila.llmgateway.bootstrap;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record BootstrapRequest(
        @NotBlank @Email String email,
        @NotBlank @Size(max = 100) String keyName
) {}
