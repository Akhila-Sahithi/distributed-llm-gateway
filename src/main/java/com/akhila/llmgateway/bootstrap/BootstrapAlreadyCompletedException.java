package com.akhila.llmgateway.bootstrap;

public class BootstrapAlreadyCompletedException extends RuntimeException {

    public BootstrapAlreadyCompletedException() {
        super("Initial bootstrap has already been completed");
    }
}
