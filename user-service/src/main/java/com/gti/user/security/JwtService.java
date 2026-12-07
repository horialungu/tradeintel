package com.gti.user.security;

import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

import com.gti.user.config.AuthProperties;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.stereotype.Component;

/**
 * Issues and verifies HS256 JSON Web Tokens. The gateway verifies the same tokens with the same secret.
 * Only HS256 is accepted, so a token with "alg":"none" or another algorithm is always rejected.
 */
@Component
public class JwtService {

    public static final String ISSUER = "gti";

    public record Claims(String username, String role, Instant expiresAt) {
    }

    private final byte[] secret;
    private final int tokenMinutes;

    public JwtService(AuthProperties props) {
        String s = props.jwtSecret();
        if (s == null || s.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("app.auth.jwt-secret (JWT_SECRET) must be set and at least 32 bytes long");
        }
        this.secret = s.getBytes(StandardCharsets.UTF_8);
        this.tokenMinutes = props.tokenMinutes();
    }

    public String issue(String username, String role) {
        Instant now = Instant.now();
        Instant exp = now.plusSeconds(tokenMinutes * 60L);
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
            .issuer(ISSUER)
            .subject(username)
            .claim("role", role)
            .issueTime(Date.from(now))
            .expirationTime(Date.from(exp))
            .jwtID(UUID.randomUUID().toString())
            .build();
        try {
            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            jwt.sign(new MACSigner(secret));
            return jwt.serialize();
        }
        catch (JOSEException ex) {
            throw new IllegalStateException("Could not sign token", ex);
        }
    }

    public Instant expiryOf(String token) {
        return verify(token).map(Claims::expiresAt).orElseThrow();
    }

    /** Empty when the token is malformed, tampered with, expired, from another issuer or signed with another algorithm. */
    public Optional<Claims> verify(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            SignedJWT jwt = SignedJWT.parse(token);
            if (!JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm()) || !jwt.verify(new MACVerifier(secret))) {
                return Optional.empty();
            }
            JWTClaimsSet c = jwt.getJWTClaimsSet();
            if (!ISSUER.equals(c.getIssuer()) || c.getExpirationTime() == null
                    || c.getExpirationTime().before(new Date())) {
                return Optional.empty();
            }
            String role = c.getStringClaim("role");
            if (c.getSubject() == null || role == null) {
                return Optional.empty();
            }
            return Optional.of(new Claims(c.getSubject(), role, c.getExpirationTime().toInstant()));
        }
        catch (ParseException | JOSEException ex) {
            return Optional.empty();
        }
    }
}