package com.github.accessreport.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import org.springframework.web.reactive.function.client.WebClient;

import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;

@Configuration
@EnableConfigurationProperties(GitHubConfig.GitHubProperties.class)
@Slf4j
public class GitHubConfig {

    /**
     * Typed binding for all github.api.* properties in application.yml.
     */
    @Data
    @ConfigurationProperties(prefix = "github.api")
    public static class GitHubProperties {
        private String baseUrl;
        private String token;
        private int perPage;
        private int maxConcurrency;
    }

    /**
     * Configured WebClient with:
     *  - Base URL pointing to GitHub REST API
     *  - Bearer token authentication header
     *  - GitHub API v3 Accept header
     *  - Request/response debug logging filter
     */
    @Bean
    public WebClient gitHubWebClient(GitHubProperties props) {
        return WebClient.builder()
                .baseUrl(props.getBaseUrl())
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + props.getToken())
                .defaultHeader(HttpHeaders.ACCEPT, "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28")
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .filter(rateLimitLoggingFilter())
                .build();
    }

    /**
     * Exchange filter that logs the remaining GitHub rate limit after each response.
     * This allows operators to monitor usage and avoid hitting the 5000 req/hr cap.
     */
    private ExchangeFilterFunction rateLimitLoggingFilter() {
        return ExchangeFilterFunction.ofResponseProcessor(response -> {
            String remaining = response.headers().asHttpHeaders()
                    .getFirst("X-RateLimit-Remaining");
            String resetEpoch = response.headers().asHttpHeaders()
                    .getFirst("X-RateLimit-Reset");
            if (remaining != null) {
                log.debug("GitHub rate limit remaining: {}, resets at epoch: {}",
                        remaining, resetEpoch);
            }
            return Mono.just(response);
        });
    }
}
