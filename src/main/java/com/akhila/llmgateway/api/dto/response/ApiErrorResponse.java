package com.akhila.llmgateway.api.dto.response;

public record ApiErrorResponse(
        String error,
        String message) {
}