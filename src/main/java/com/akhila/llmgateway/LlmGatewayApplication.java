package com.akhila.llmgateway;

import com.akhila.llmgateway.provider.config.OpenAiCompatibleProviderProperties;
import com.akhila.llmgateway.provider.config.ProviderRetryProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import com.akhila.llmgateway.ratelimit.config.RateLimitProperties;
import com.akhila.llmgateway.provider.config.ProviderCircuitBreakerProperties;

@SpringBootApplication
@EnableConfigurationProperties({
		OpenAiCompatibleProviderProperties.class,
		ProviderRetryProperties.class,
		RateLimitProperties.class,
		ProviderCircuitBreakerProperties.class
})
public class LlmGatewayApplication {

	public static void main(String[] args) {
		SpringApplication.run(LlmGatewayApplication.class, args);
	}
}