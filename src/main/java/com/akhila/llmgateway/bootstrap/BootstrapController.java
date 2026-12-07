package com.akhila.llmgateway.bootstrap;

import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/bootstrap")
public class BootstrapController {

    private final BootstrapService bootstrapService;
    private final String bootstrapToken;

    public BootstrapController(
            BootstrapService bootstrapService,
            @Value("${app.bootstrap.token:}") String bootstrapToken) {
        this.bootstrapService = bootstrapService;
        this.bootstrapToken = bootstrapToken;
    }

    @PostMapping
    public ResponseEntity<BootstrapResponse> bootstrap(
            @RequestHeader(value = "X-Bootstrap-Token", required = false) String suppliedToken,
            @Valid @RequestBody BootstrapRequest request) {

        if (bootstrapToken.isBlank() || suppliedToken == null
                || !MessageDigest.isEqual(
                        bootstrapToken.getBytes(StandardCharsets.UTF_8),
                        suppliedToken.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "Invalid bootstrap token");
        }

        BootstrapResponse response = bootstrapService.bootstrap(
                request.email(), request.keyName());

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
