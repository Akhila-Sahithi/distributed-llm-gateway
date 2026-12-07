package com.akhila.llmgateway.bootstrap;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class BootstrapExceptionHandler {

    @ExceptionHandler(BootstrapAlreadyCompletedException.class)
    public ResponseEntity<Map<String, String>> handleAlreadyCompleted(
            BootstrapAlreadyCompletedException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("error", exception.getMessage()));
    }
}
