package com.gti.gateway;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Rejects /api/** calls that do not carry the configured X-API-Key header.
 * Disabled when no key is configured (local development).
 */
@Component
public class ApiKeyFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(ApiKeyFilter.class);
    static final String HEADER = "X-API-Key";

    private final byte[] expected;

    public ApiKeyFilter(@Value("${gateway.api-key:}") String apiKey) {
        this.expected = apiKey.getBytes(StandardCharsets.UTF_8);
        if (apiKey.isBlank()) {
            log.warn("gateway.api-key is empty: API key check is DISABLED");
        }
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        boolean protectedPath = request.getURI().getPath().startsWith("/api/");
        if (expected.length == 0 || !protectedPath || request.getMethod() == HttpMethod.OPTIONS) {
            return chain.filter(exchange);
        }
        String given = request.getHeaders().getFirst(HEADER);
        if (given != null && MessageDigest.isEqual(expected, given.getBytes(StandardCharsets.UTF_8))) {
            return chain.filter(exchange);
        }
        log.info("Rejected request to {} (missing or invalid API key)", request.getURI().getPath());
        exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
        return exchange.getResponse().setComplete();
    }

    @Override
    public int getOrder() {
        return -100;
    }
}
