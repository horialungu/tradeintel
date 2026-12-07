package com.gti.gateway;

import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.util.Date;
import java.util.Optional;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Verifies the HS256 tokens issued by user-service (same secret). Anything unusual is simply "invalid":
 * bad signature, other algorithm (including "none"), wrong issuer, expired, or missing claims.
 */
@Component
public class JwtVerifier {

    public record Identity(String username, String role) {
    }

    private final byte[] secret;

    public JwtVerifier(@Value("${gateway.jwt-secret:}") String secret) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("gateway.jwt-secret (JWT_SECRET) must be set and at least 32 bytes long, "
                    + "and must equal the secret of user-service");
        }
        this.secret = bytes;
    }

    public Optional<Identity> verify(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            SignedJWT jwt = SignedJWT.parse(token);
            if (!JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm()) || !jwt.verify(new MACVerifier(secret))) {
                return Optional.empty();
            }
            JWTClaimsSet c = jwt.getJWTClaimsSet();
            String role = c.getStringClaim("role");
            if (!"gti".equals(c.getIssuer()) || c.getSubject() == null || role == null
                    || c.getExpirationTime() == null || c.getExpirationTime().before(new Date())) {
                return Optional.empty();
            }
            return Optional.of(new Identity(c.getSubject(), role));
        }
        catch (ParseException | JOSEException ex) {
            return Optional.empty();
        }
    }
}