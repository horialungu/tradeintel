package com.gti.user.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Authentication settings. The JWT secret and the admin password come from the environment, never from the code. */
@ConfigurationProperties(prefix = "app.auth")
public record AuthProperties(
        String jwtSecret,
        @DefaultValue("120") int tokenMinutes,
        @DefaultValue("admin") String adminUsername,
        String adminPassword,
        @DefaultValue("5") int maxFailures,
        @DefaultValue("300") int lockSeconds) {
}