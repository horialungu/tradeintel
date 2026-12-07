package com.gti.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Date;

import com.gti.user.config.AuthProperties;
import com.gti.user.security.JwtService;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-with-more-than-32-bytes!!";

    private static JwtService service(String secret, int minutes) {
        return new JwtService(new AuthProperties(secret, minutes, "admin", null, 5, 300));
    }

    @Test
    void anIssuedTokenVerifiesAndCarriesUserAndRole() {
        JwtService jwt = service(SECRET, 60);
        var claims = jwt.verify(jwt.issue("alice", "ADMIN")).orElseThrow();
        assertThat(claims.username()).isEqualTo("alice");
        assertThat(claims.role()).isEqualTo("ADMIN");
        assertThat(claims.expiresAt()).isAfter(java.time.Instant.now());
    }

    @Test
    void aTokenSignedWithAnotherSecretIsRejected() {
        String token = service("another-secret-that-is-long-enough-1234", 60).issue("alice", "USER");
        assertThat(service(SECRET, 60).verify(token)).isEmpty();
    }

    @Test
    void anExpiredTokenIsRejected() throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder().issuer("gti").subject("alice").claim("role", "USER")
            .expirationTime(new Date(System.currentTimeMillis() - 60_000)).build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(SECRET.getBytes(StandardCharsets.UTF_8)));
        assertThat(service(SECRET, 60).verify(jwt.serialize())).isEmpty();
    }

    @Test
    void anUnsignedAlgNoneTokenIsRejected() {
        Base64.Encoder b64 = Base64.getUrlEncoder().withoutPadding();
        String header = b64.encodeToString("{\"alg\":\"none\"}".getBytes(StandardCharsets.UTF_8));
        String payload = b64.encodeToString(("{\"iss\":\"gti\",\"sub\":\"mallory\",\"role\":\"ADMIN\",\"exp\":"
                + (System.currentTimeMillis() / 1000 + 3600) + "}").getBytes(StandardCharsets.UTF_8));
        assertThat(service(SECRET, 60).verify(header + "." + payload + ".")).isEmpty();
    }

    @Test
    void aTokenFromAnotherIssuerIsRejected() throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder().issuer("someone-else").subject("alice").claim("role", "USER")
            .expirationTime(new Date(System.currentTimeMillis() + 60_000)).build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(SECRET.getBytes(StandardCharsets.UTF_8)));
        assertThat(service(SECRET, 60).verify(jwt.serialize())).isEmpty();
    }

    @Test
    void garbageNullAndEmptyInputAreRejectedWithoutExceptions() {
        JwtService jwt = service(SECRET, 60);
        assertThat(jwt.verify(null)).isEmpty();
        assertThat(jwt.verify("")).isEmpty();
        assertThat(jwt.verify("a.b.c")).isEmpty();
    }

    @Test
    void theServiceRefusesToStartWithAMissingOrShortSecret() {
        assertThatThrownBy(() -> service(null, 60)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service("too-short", 60)).isInstanceOf(IllegalStateException.class);
    }
}