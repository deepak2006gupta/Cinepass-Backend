package com.movie.user;

import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class DataLoader implements CommandLineRunner {

    private static final int MIN_ADMIN_PASSWORD_LENGTH = 12;

    private final UserRepository repo;
    private final String adminEmail;
    private final String adminPassword;
    private final BCryptPasswordEncoder passwordEncoder =
            new BCryptPasswordEncoder();

    public DataLoader(
            UserRepository repo,
            @Value("${app.bootstrap-admin.email:}") String adminEmail,
            @Value("${app.bootstrap-admin.password:}") String adminPassword) {
        this.repo = repo;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run(String... args) {
        boolean emailProvided = adminEmail != null && !adminEmail.isBlank();
        boolean passwordProvided =
                adminPassword != null && !adminPassword.isBlank();

        if (!emailProvided && !passwordProvided) {
            return;
        }

        if (!emailProvided || !passwordProvided) {
            throw new IllegalStateException(
                    "Set both ADMIN_EMAIL and ADMIN_PASSWORD to bootstrap an administrator");
        }

        String normalizedEmail = adminEmail.trim().toLowerCase(Locale.ROOT);
        if (!normalizedEmail.matches("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$")) {
            throw new IllegalStateException(
                    "ADMIN_EMAIL must be a valid email address");
        }

        if (adminPassword.length() < MIN_ADMIN_PASSWORD_LENGTH) {
            throw new IllegalStateException(
                    "ADMIN_PASSWORD must contain at least 12 characters");
        }

        if (repo.existsByEmail(normalizedEmail)) {
            return;
        }

        User admin = new User();
        admin.setName("Administrator");
        admin.setEmail(normalizedEmail);
        admin.setPasswordHash(passwordEncoder.encode(adminPassword));
        admin.setRole("ADMIN");
        admin.setEnabled(true);
        repo.save(admin);
    }
}
