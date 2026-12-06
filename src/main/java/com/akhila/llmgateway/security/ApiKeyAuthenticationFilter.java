
package com.akhila.llmgateway.security;

import com.akhila.llmgateway.apikey.ApiKey;
import com.akhila.llmgateway.apikey.ApiKeyAuthenticator;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

    private final ApiKeyAuthenticator apiKeyAuthenticator;

    public ApiKeyAuthenticationFilter(ApiKeyAuthenticator apiKeyAuthenticator) {
        this.apiKeyAuthenticator = apiKeyAuthenticator;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String authorizationHeader = request.getHeader("Authorization");

        if (authorizationHeader != null
                && authorizationHeader.startsWith("Bearer ")) {

            String rawKey = authorizationHeader.substring(7).trim();

            Optional<ApiKey> authenticatedKey = apiKeyAuthenticator.authenticate(rawKey);

            authenticatedKey.ifPresent(apiKey -> {
                var authentication = new UsernamePasswordAuthenticationToken(
                        apiKey,
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_API_CLIENT")));

                SecurityContextHolder.getContext()
                        .setAuthentication(authentication);
            });
        }

        filterChain.doFilter(request, response);
    }
}
