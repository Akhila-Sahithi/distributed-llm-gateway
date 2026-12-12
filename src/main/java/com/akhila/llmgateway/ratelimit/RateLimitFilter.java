
package com.akhila.llmgateway.ratelimit;

import com.akhila.llmgateway.api.dto.response.ApiErrorResponse;
import com.akhila.llmgateway.apikey.ApiKey;
import com.akhila.llmgateway.ratelimit.config.RateLimitProperties;
import tools.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class RateLimitFilter extends OncePerRequestFilter {

    private static final String CHAT_COMPLETIONS_PATH = "/v1/chat/completions";

    private final RedisRateLimiter rateLimiter;
    private final RateLimitProperties properties;
    private final ObjectMapper objectMapper;

    public RateLimitFilter(
            RedisRateLimiter rateLimiter,
            RateLimitProperties properties,
            ObjectMapper objectMapper) {
        this.rateLimiter = rateLimiter;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !properties.enabled()
                || !request.getMethod().equals("POST")
                || !request.getRequestURI().equals(CHAT_COMPLETIONS_PATH);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null
                || !(authentication.getPrincipal() instanceof ApiKey apiKey)) {
            filterChain.doFilter(request, response);
            return;
        }

        RateLimitResult result = rateLimiter.checkLimit(apiKey.getId());

        if (result.allowed()) {
            filterChain.doFilter(request, response);
            return;
        }

        long retryAfter = Math.max(1, result.remainingSeconds());

        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader("Retry-After", String.valueOf(retryAfter));
        response.setContentType("application/json");

        objectMapper.writeValue(
                response.getOutputStream(),
                new ApiErrorResponse(
                        "rate_limit_exceeded",
                        "Too many requests. Please try again later."));
    }
}
