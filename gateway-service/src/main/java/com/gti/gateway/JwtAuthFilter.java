package com.gti.gateway;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Single place where access is decided:
 * <ul>
 * <li>login and registration are public;</li>
 * <li>every other /api/** call needs a valid Bearer token (401 otherwise);</li>
 * <li>changing or inspecting the document index, and the evaluation, need the ADMIN role (403 otherwise).</li>
 * </ul>
 * Identity headers sent by clients are always removed and replaced by the verified ones, so they cannot be spoofed.
 */
@Component
public class JwtAuthFilter implements GlobalFilter, Ordered {

    public static final String USER_HEADER = "X-User-Name";
    public static final String ROLE_HEADER = "X-User-Role";
    private static final Logger log = LoggerFactory.getLogger(JwtAuthFilter.class);

    private final JwtVerifier verifier;

    public JwtAuthFilter(JwtVerifier verifier) {
        this.verifier = verifier;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();
        HttpMethod method = request.getMethod();

        if (!path.startsWith("/api/") || method == HttpMethod.OPTIONS) {
            return chain.filter(strip(exchange));
        }
        if (method == HttpMethod.POST && (path.equals("/api/auth/login") || path.equals("/api/auth/register"))) {
            return chain.filter(strip(exchange));
        }

        String header = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        String token = header != null && header.startsWith("Bearer ") ? header.substring(7).trim() : null;
        var identity = verifier.verify(token);
        if (identity.isEmpty()) {
            log.info("401 for {} {} (missing or invalid token)", method, path);
            return reject(exchange, HttpStatus.UNAUTHORIZED);
        }
        if (adminOnly(method, path) && !"ADMIN".equals(identity.get().role())) {
            log.info("403 for {} {} (user {} has role {})", method, path, identity.get().username(), identity.get().role());
            return reject(exchange, HttpStatus.FORBIDDEN);
        }
        ServerHttpRequest verified = request.mutate().headers(h -> {
            h.remove(USER_HEADER);
            h.remove(ROLE_HEADER);
            h.set(USER_HEADER, identity.get().username());
            h.set(ROLE_HEADER, identity.get().role());
        }).build();
        return chain.filter(exchange.mutate().request(verified).build());
    }

    /** Anything that changes the index, plus the admin-only inspection endpoints. */
    static boolean adminOnly(HttpMethod method, String path) {
        if (path.equals("/api/rag/eval")) {
            return true;
        }
        if (path.startsWith("/api/documents")) {
            boolean read = method == HttpMethod.GET || method == HttpMethod.HEAD;
            boolean inspection = path.equals("/api/documents/reconcile") || path.contains("/chunks");
            return !read || inspection;
        }
        return false;
    }

    private static ServerWebExchange strip(ServerWebExchange exchange) {
        ServerHttpRequest clean = exchange.getRequest().mutate().headers(h -> {
            h.remove(USER_HEADER);
            h.remove(ROLE_HEADER);
        }).build();
        return exchange.mutate().request(clean).build();
    }

    private static Mono<Void> reject(ServerWebExchange exchange, HttpStatus status) {
        exchange.getResponse().setStatusCode(status);
        return exchange.getResponse().setComplete();
    }

    @Override
    public int getOrder() {
        return -100;
    }
}