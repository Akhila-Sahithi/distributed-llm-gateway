package com.akhila.llmgateway.provider;

import java.time.Duration;
import org.springframework.stereotype.Component;

@Component
public class ProviderRetrySleeper {

    public void sleep(Duration duration) throws InterruptedException {
        Thread.sleep(duration.toMillis());
    }
}
