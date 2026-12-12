
package com.akhila.llmgateway.security;

import com.akhila.llmgateway.apikey.ApiKeyAuthenticator;
import com.akhila.llmgateway.ratelimit.RateLimitFilter;
import com.akhila.llmgateway.ratelimit.RedisRateLimiter;
import com.akhila.llmgateway.ratelimit.config.RateLimitProperties;
import com.akhila.llmgateway.requestid.RequestIdFilter;
import tools.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;

@Configuration
public class SecurityConfig {

        @Bean
        public SecurityFilterChain securityFilterChain(
                        HttpSecurity http,
                        ApiKeyAuthenticator apiKeyAuthenticator,
                        RedisRateLimiter rateLimiter,
                        RateLimitProperties rateLimitProperties,
                        ObjectMapper objectMapper) throws Exception {

                ApiKeyAuthenticationFilter apiKeyFilter = new ApiKeyAuthenticationFilter(apiKeyAuthenticator);

                RequestIdFilter requestIdFilter = new RequestIdFilter();

                RateLimitFilter rateLimitFilter = new RateLimitFilter(
                                rateLimiter,
                                rateLimitProperties,
                                objectMapper);

                http
                                .csrf(csrf -> csrf.disable())

                                .formLogin(form -> form.disable())

                                .httpBasic(basic -> basic.disable())

                                .sessionManagement(session -> session.sessionCreationPolicy(
                                                SessionCreationPolicy.STATELESS))

                                .exceptionHandling(exception -> exception.authenticationEntryPoint(
                                                new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))

                                .authorizeHttpRequests(auth -> auth
                                                .requestMatchers("/health", "/bootstrap").permitAll()
                                                .anyRequest().authenticated())

                                .addFilterBefore(
                                                apiKeyFilter,
                                                UsernamePasswordAuthenticationFilter.class)

                                .addFilterBefore(
                                                requestIdFilter,
                                                ApiKeyAuthenticationFilter.class)

                                .addFilterAfter(
                                                rateLimitFilter,
                                                ApiKeyAuthenticationFilter.class);

                return http.build();
        }
}
