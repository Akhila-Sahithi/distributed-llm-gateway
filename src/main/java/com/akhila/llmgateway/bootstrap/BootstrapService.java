package com.akhila.llmgateway.bootstrap;

import com.akhila.llmgateway.apikey.ApiKey;
import com.akhila.llmgateway.apikey.ApiKeyGenerator;
import com.akhila.llmgateway.apikey.ApiKeyRepository;
import com.akhila.llmgateway.apikey.GeneratedApiKey;
import com.akhila.llmgateway.user.User;
import com.akhila.llmgateway.user.UserRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BootstrapService {

    private final JdbcTemplate jdbcTemplate;
    private final UserRepository userRepository;
    private final ApiKeyRepository apiKeyRepository;
    private final ApiKeyGenerator apiKeyGenerator;

    public BootstrapService(
            JdbcTemplate jdbcTemplate,
            UserRepository userRepository,
            ApiKeyRepository apiKeyRepository,
            ApiKeyGenerator apiKeyGenerator) {
        this.jdbcTemplate = jdbcTemplate;
        this.userRepository = userRepository;
        this.apiKeyRepository = apiKeyRepository;
        this.apiKeyGenerator = apiKeyGenerator;
    }

    @Transactional
    public BootstrapResponse bootstrap(String email, String keyName) {
        // Serialize bootstrap attempts until this transaction completes.
        jdbcTemplate.execute("LOCK TABLE users IN EXCLUSIVE MODE");

        if (userRepository.count() > 0) {
            throw new BootstrapAlreadyCompletedException();
        }

        User user = userRepository.saveAndFlush(new User(email));

        GeneratedApiKey generatedKey = apiKeyGenerator.generateApiKey();

        ApiKey apiKey = new ApiKey(user.getId(), keyName, generatedKey);
        apiKeyRepository.saveAndFlush(apiKey);

        // The raw key is returned once; only its hash and prefix are stored.
        return new BootstrapResponse(
                user.getId(),
                user.getEmail(),
                generatedKey.rawKey());
    }
}
