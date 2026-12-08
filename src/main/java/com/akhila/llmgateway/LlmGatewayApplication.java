package com.akhila.llmgateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import com.akhila.llmgateway.provider.config.OpenAiCompatibleProviderProperties;

@SpringBootApplication
@EnableConfigurationProperties(OpenAiCompatibleProviderProperties.class)
public class LlmGatewayApplication {

	public static void main(String[] args) {
		SpringApplication.run(LlmGatewayApplication.class, args);
	}

}
