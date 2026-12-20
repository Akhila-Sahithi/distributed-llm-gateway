
package com.akhila.llmgateway.api;

import com.akhila.llmgateway.api.dto.response.ApiErrorResponse;
import com.akhila.llmgateway.provider.exception.NonRetryableProviderException;
import com.akhila.llmgateway.provider.exception.ProviderCircuitBreakerOpenException;
import com.akhila.llmgateway.provider.exception.RetryableProviderException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ChatCompletionExceptionHandler {

        @ExceptionHandler(IllegalArgumentException.class)
        public ResponseEntity<ApiErrorResponse> handleIllegalArgument(
                        IllegalArgumentException exception) {

                return ResponseEntity.badRequest().body(
                                new ApiErrorResponse(
                                                "invalid_request",
                                                "The request contains an invalid value"));
        }

        @ExceptionHandler(MethodArgumentNotValidException.class)
        public ResponseEntity<ApiErrorResponse> handleValidation(
                        MethodArgumentNotValidException exception) {

                return ResponseEntity.badRequest().body(
                                new ApiErrorResponse(
                                                "invalid_request",
                                                "Request validation failed"));
        }

        @ExceptionHandler(HttpMessageNotReadableException.class)
        public ResponseEntity<ApiErrorResponse> handleUnreadableRequest(
                        HttpMessageNotReadableException exception) {

                return ResponseEntity.badRequest().body(
                                new ApiErrorResponse(
                                                "invalid_request",
                                                "The request body is missing or malformed"));
        }

        @ExceptionHandler(NonRetryableProviderException.class)
        public ResponseEntity<ApiErrorResponse> handleNonRetryableProvider(
                        NonRetryableProviderException exception) {

                return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(
                                new ApiErrorResponse(
                                                "provider_error",
                                                "The upstream provider could not process the request"));
        }

        @ExceptionHandler(RetryableProviderException.class)
        public ResponseEntity<ApiErrorResponse> handleRetryableProvider(
                        RetryableProviderException exception) {

                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(
                                new ApiErrorResponse(
                                                "provider_unavailable",
                                                "The upstream provider is temporarily unavailable"));
        }

        @ExceptionHandler(ProviderCircuitBreakerOpenException.class)
        public ResponseEntity<ApiErrorResponse> handleCircuitBreakerOpen(
                        ProviderCircuitBreakerOpenException exception) {

                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(
                                new ApiErrorResponse(
                                                "provider_unavailable",
                                                "The upstream provider is temporarily unavailable"));
        }
}
