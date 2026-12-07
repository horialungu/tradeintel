package com.gti.user.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import com.gti.user.config.AuthProperties;
import com.gti.user.model.UserAccount;
import com.gti.user.model.UserRepository;
import com.gti.user.security.JwtService;
import com.gti.user.service.AuthException.Kind;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    public record Session(String token, String tokenType, String username, String role, Instant expiresAt) {
    }

    private record Attempts(int count, Instant since) {
    }

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final Pattern USERNAME = Pattern.compile("[a-z0-9_.-]{3,32}");
    private static final int MIN_PASSWORD = 8;
    private static final int MAX_PASSWORD = 72; // BCrypt ignores everything after 72 bytes

    private final UserRepository users;
    private final JwtService jwt;
    private final AuthProperties props;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    /** Hash compared against when the user does not exist, so both failure cases take the same time. */
    private final String dummyHash = encoder.encode("not-a-real-password");
    private final Map<String, Attempts> failures = new ConcurrentHashMap<>();

    public AuthService(UserRepository users, JwtService jwt, AuthProperties props) {
        this.users = users;
        this.jwt = jwt;
        this.props = props;
    }

    public UserAccount register(String rawUsername, String password) {
        String username = normalize(rawUsername);
        if (username == null || !USERNAME.matcher(username).matches()) {
            throw new AuthException(Kind.BAD_REQUEST,
                    "Username must have 3 to 32 characters: lowercase letters, digits, dot, dash or underscore");
        }
        checkPassword(password);
        if (users.existsByUsername(username)) {
            throw new AuthException(Kind.CONFLICT, "That username is already taken");
        }
        UserAccount saved = users.save(new UserAccount(username, encoder.encode(password), UserAccount.ROLE_USER));
        log.info("Registered user {}", username);
        return saved;
    }

    public Session login(String rawUsername, String password) {
        String username = normalize(rawUsername);
        if (username == null || password == null) {
            throw new AuthException(Kind.UNAUTHORIZED, "Invalid username or password");
        }
        throttleCheck(username);
        UserAccount account = users.findByUsername(username).orElse(null);
        boolean ok = encoder.matches(password, account != null ? account.getPasswordHash() : dummyHash) && account != null;
        if (!ok) {
            recordFailure(username);
            log.warn("Failed login for {}", username);
            throw new AuthException(Kind.UNAUTHORIZED, "Invalid username or password");
        }
        failures.remove(username);
        String token = jwt.issue(account.getUsername(), account.getRole());
        return new Session(token, "Bearer", account.getUsername(), account.getRole(), jwt.expiryOf(token));
    }

    /** Creates the first administrator from configuration. Does nothing when no admin password is configured. */
    public void seedAdmin() {
        String name = normalize(props.adminUsername());
        String password = props.adminPassword();
        if (password == null || password.isBlank()) {
            log.warn("No ADMIN_PASSWORD configured: no administrator account was created");
            return;
        }
        if (name == null || users.existsByUsername(name)) {
            return;
        }
        checkPassword(password);
        users.save(new UserAccount(name, encoder.encode(password), UserAccount.ROLE_ADMIN));
        log.info("Created administrator account '{}'", name);
    }

    private void checkPassword(String password) {
        if (password == null || password.length() < MIN_PASSWORD) {
            throw new AuthException(Kind.BAD_REQUEST, "Password must have at least " + MIN_PASSWORD + " characters");
        }
        if (password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > MAX_PASSWORD) {
            throw new AuthException(Kind.BAD_REQUEST, "Password must have at most " + MAX_PASSWORD + " bytes");
        }
    }

    private void throttleCheck(String username) {
        Attempts a = failures.get(username);
        if (a == null) {
            return;
        }
        if (Duration.between(a.since(), Instant.now()).getSeconds() > props.lockSeconds()) {
            failures.remove(username);
        }
        else if (a.count() >= props.maxFailures()) {
            throw new AuthException(Kind.TOO_MANY_ATTEMPTS, "Too many failed attempts. Try again in a few minutes.");
        }
    }

    private void recordFailure(String username) {
        failures.merge(username, new Attempts(1, Instant.now()),
                (old, ignored) -> new Attempts(old.count() + 1, old.since()));
    }

    private static String normalize(String username) {
        return username == null ? null : username.strip().toLowerCase(Locale.ROOT);
    }
}