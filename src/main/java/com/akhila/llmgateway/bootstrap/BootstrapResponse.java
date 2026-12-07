package com.akhila.llmgateway.bootstrap;

import java.util.UUID;

public record BootstrapResponse(
        UUID userId,
        String email,
        String apiKey
) {}
