package com.gti.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.concurrent.atomic.AtomicReference;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

class JwtAuthFilterTest {

    private static final String SECRET = "gateway-test-secret-longer-than-32-bytes!";
    private final JwtAuthFilter filter = new JwtAuthFilter(new JwtVerifier(SECRET));

    private static String token(String user, String role, long expiresInMs, String secret) throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder().issuer("gti").subject(user).claim("role", role)
            .expirationTime(new Date(System.currentTimeMillis() + expiresInMs)).build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(secret.getBytes(StandardCharsets.UTF_8)));
        return jwt.serialize();
    }

    /** Runs the filter; returns the exchange the downstream chain saw, or null if the request was stopped. */
    private record Result(MockServerWebExchange exchange, ServerWebExchange passedOn) {
        HttpStatus status() { return (HttpStatus) exchange.getResponse().getStatusCode(); }
    }

    private Result call(HttpMethod method, String path, String bearer, String... extraHeaders) {
        MockServerHttpRequest.BaseBuilder<?> b = MockServerHttpRequest.method(method, path);
        if (bearer != null) {
            b.header("Authorization", "Bearer " + bearer);
        }
        for (int i = 0; i + 1 < extraHeaders.length; i += 2) {
            b.header(extraHeaders[i], extraHeaders[i + 1]);
        }
        MockServerWebExchange exchange = MockServerWebExchange.from(b.build());
        AtomicReference<ServerWebExchange> passed = new AtomicReference<>();
        GatewayFilterChain chain = e -> { passed.set(e); return Mono.empty(); };
        filter.filter(exchange, chain).block();
        return new Result(exchange, passed.get());
    }

    @Test
    void loginAndRegistrationArePublic() {
        assertThat(call(HttpMethod.POST, "/api/auth/login", null).passedOn()).isNotNull();
        assertThat(call(HttpMethod.POST, "/api/auth/register", null).passedOn()).isNotNull();
    }

    @Test
    void everythingElseUnderApiNeedsAToken() {
        for (String path : new String[] { "/api/commodities", "/api/documents", "/api/ai/chat", "/api/auth/me" }) {
            Result r = call(HttpMethod.GET, path, null);
            assertThat(r.passedOn()).as(path).isNull();
            assertThat(r.status()).as(path).isEqualTo(HttpStatus.UNAUTHORIZED);
        }
    }

    @Test
    void aValidUserTokenReachesTheService_withVerifiedIdentityHeaders() throws Exception {
        Result r = call(HttpMethod.GET, "/api/commodities", token("alice", "USER", 60_000, SECRET));
        assertThat(r.passedOn()).isNotNull();
        var h = r.passedOn().getRequest().getHeaders();
        assertThat(h.getFirst("X-User-Name")).isEqualTo("alice");
        assertThat(h.getFirst("X-User-Role")).isEqualTo("USER");
    }

    @Test
    void identityHeadersSentByTheClientCanNotBeSpoofed() throws Exception {
        Result r = call(HttpMethod.GET, "/api/commodities", token("alice", "USER", 60_000, SECRET),
                "X-User-Role", "ADMIN", "X-User-Name", "root");
        var h = r.passedOn().getRequest().getHeaders();
        assertThat(h.get("X-User-Role")).containsExactly("USER");
        assertThat(h.get("X-User-Name")).containsExactly("alice");
        // and on public routes they are simply dropped
        Result login = call(HttpMethod.POST, "/api/auth/login", null, "X-User-Role", "ADMIN");
        assertThat(login.passedOn().getRequest().getHeaders().containsHeader("X-User-Role")).isFalse();
    }

    @Test
    void expiredTamperedAndForeignTokensAreRejected() throws Exception {
        String good = token("alice", "USER", 60_000, SECRET);
        String[] bad = {
            token("alice", "USER", -60_000, SECRET),
            token("alice", "ADMIN", 60_000, "a-completely-different-secret-of-32-bytes+"),
            good.substring(0, good.length() - 4) + "AAAA",
            "not.a.jwt", "" };
        for (String t : bad) {
            assertThat(call(HttpMethod.GET, "/api/commodities", t).status()).as(t).isEqualTo(HttpStatus.UNAUTHORIZED);
        }
    }

    @Test
    void anUnsignedAlgNoneTokenIsRejected() {
        var b64 = java.util.Base64.getUrlEncoder().withoutPadding();
        String forged = b64.encodeToString("{\"alg\":\"none\"}".getBytes(StandardCharsets.UTF_8)) + "."
                + b64.encodeToString(("{\"iss\":\"gti\",\"sub\":\"x\",\"role\":\"ADMIN\",\"exp\":"
                        + (System.currentTimeMillis() / 1000 + 3600) + "}").getBytes(StandardCharsets.UTF_8)) + ".";
        assertThat(call(HttpMethod.GET, "/api/documents", forged).status()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void anOrdinaryUserCanReadAndAskButNotChangeTheIndex() throws Exception {
        String user = token("alice", "USER", 60_000, SECRET);
        assertThat(call(HttpMethod.GET, "/api/documents", user).passedOn()).isNotNull();
        assertThat(call(HttpMethod.POST, "/api/ai/chat", user).passedOn()).isNotNull();
        assertThat(call(HttpMethod.POST, "/api/rag/search", user).passedOn()).isNotNull();
        for (Object[] c : new Object[][] { { HttpMethod.POST, "/api/documents" }, { HttpMethod.DELETE, "/api/documents/doc-1" },
                { HttpMethod.POST, "/api/documents/reindex" }, { HttpMethod.GET, "/api/documents/reconcile" },
                { HttpMethod.GET, "/api/documents/doc-1/chunks" }, { HttpMethod.GET, "/api/rag/eval" } }) {
            Result r = call((HttpMethod) c[0], (String) c[1], user);
            assertThat(r.passedOn()).as(c[0] + " " + c[1]).isNull();
            assertThat(r.status()).as(c[0] + " " + c[1]).isEqualTo(HttpStatus.FORBIDDEN);
        }
    }

    @Test
    void anAdministratorCanDoEverything() throws Exception {
        String admin = token("boss", "ADMIN", 60_000, SECRET);
        for (Object[] c : new Object[][] { { HttpMethod.POST, "/api/documents" }, { HttpMethod.DELETE, "/api/documents/doc-1" },
                { HttpMethod.POST, "/api/documents/reindex" }, { HttpMethod.GET, "/api/documents/reconcile" },
                { HttpMethod.GET, "/api/rag/eval" } }) {
            assertThat(call((HttpMethod) c[0], (String) c[1], admin).passedOn()).as(c[0] + " " + c[1]).isNotNull();
        }
    }

    @Test
    void nonApiPathsLikeHealthChecksAreNotBlocked() {
        assertThat(call(HttpMethod.GET, "/actuator/health", null).passedOn()).isNotNull();
    }

    @Test
    void thePreflightRequestOfBrowsersIsNotBlocked() {
        assertThat(call(HttpMethod.OPTIONS, "/api/commodities", null).passedOn()).isNotNull();
    }

    @Test
    void theGatewayRefusesToStartWithoutAStrongSecret() {
        assertThatThrownBy(() -> new JwtVerifier("")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtVerifier("short")).isInstanceOf(IllegalStateException.class);
    }
}