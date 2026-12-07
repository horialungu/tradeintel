package com.gti.user.config;

import com.gti.user.service.AuthService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
public class AdminSeeder implements CommandLineRunner {

    private final AuthService auth;

    public AdminSeeder(AuthService auth) {
        this.auth = auth;
    }

    @Override
    public void run(String... args) {
        auth.seedAdmin();
    }
}