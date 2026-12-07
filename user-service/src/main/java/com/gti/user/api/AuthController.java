package com.gti.user.api;

import java.util.Map;

import com.gti.user.model.UserAccount;
import com.gti.user.security.JwtService;
import com.gti.user.service.AuthException;
import com.gti.user.service.AuthException.Kind;
import com.gti.user.service.AuthService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    public record Credentials(String username, String password) {
    }

    private final AuthService auth;
    private final JwtService jwt;

    public AuthController(AuthService auth, JwtService jwt) {
        this.auth = auth;
        this.jwt = jwt;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> register(@RequestBody Credentials body) {
        UserAccount u = auth.register(body.username(), body.password());
        return Map.of("username", u.getUsername(), "role", u.getRole());
    }

    @PostMapping("/login")
    public AuthService.Session login(@RequestBody Credentials body) {
        return auth.login(body.username(), body.password());
    }

    /** Verifies the token itself, so it is safe even if called without the gateway in front. */
    @GetMapping("/me")
    public Map<String, String> me(@RequestHeader(value = "Authorization", required = false) String header) {
        String token = header != null && header.startsWith("Bearer ") ? header.substring(7) : null;
        JwtService.Claims c = jwt.verify(token)
            .orElseThrow(() -> new AuthException(Kind.UNAUTHORIZED, "Missing or invalid token"));
        return Map.of("username", c.username(), "role", c.role());
    }
}