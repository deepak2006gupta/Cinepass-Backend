
package com.movie.user;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;

import javax.crypto.SecretKey;

import jakarta.annotation.PostConstruct;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

@Service
public class UserService {

    private final UserRepository repo;
    private final BCryptPasswordEncoder encoder =
            new BCryptPasswordEncoder();

    @Value("${jwt.secret}")
    private String secret;

    public UserService(UserRepository repo) {
        this.repo = repo;
    }

    @PostConstruct
    public void validateSecret() {

        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "JWT_SECRET environment variable is not configured"
            );
        }

        if (secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException(
                    "JWT_SECRET must contain at least 32 bytes"
            );
        }
    }

    public User register(Map<String, String> body) {

        String name = body.get("name");
        String email = body.get("email");
        String password = body.get("password");

        if (name == null || name.isBlank()
                || email == null || email.isBlank()
                || password == null || password.isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "name, email and password are required"
            );
        }

        name = name.trim();
        email = email.trim();

        if (repo.findByEmail(email) != null) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Email already registered"
            );
        }

        User user = new User();
        user.setName(name);
        user.setEmail(email);
        user.setPasswordHash(encoder.encode(password));
        user.setRole("CUSTOMER");

        return repo.save(user);
    }

    public String login(Map<String, String> body) {

        String email = body.get("email");
        String password = body.get("password");

        if (email == null || email.isBlank()
                || password == null || password.isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "email and password are required"
            );
        }

        User user = repo.findByEmail(email.trim());

        if (user == null
                || !encoder.matches(password, user.getPasswordHash())) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid email or password"
            );
        }

        return createToken(user);
    }

    public User getProfile(Long userId) {

        return repo.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "User not found"
                ));
    }

    public User updateProfile(Long userId, Map<String, String> body) {

        User user = getProfile(userId);

        String name = body.get("name");
        String email = body.get("email");

        if (name != null) {

            if (name.isBlank()) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Name cannot be empty"
                );
            }

            user.setName(name.trim());
        }

        if (email != null) {

            if (email.isBlank()) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Email cannot be empty"
                );
            }

            email = email.trim();

            if (!email.equals(user.getEmail())) {

                if (repo.findByEmail(email) != null) {
                    throw new ResponseStatusException(
                            HttpStatus.CONFLICT,
                            "Email already registered"
                    );
                }

                user.setEmail(email);
            }
        }

        return repo.save(user);
    }

    // JWT access token valid for 24 hours
    private String createToken(User user) {

        SecretKey key = Keys.hmacShaKeyFor(
                secret.getBytes(StandardCharsets.UTF_8)
        );

        return Jwts.builder()
                .subject(user.getEmail())
                .claim("userId", user.getUserId())
                .claim("role", user.getRole())
                .issuedAt(new Date())
                .expiration(new Date(
                        System.currentTimeMillis() + 24 * 60 * 60 * 1000
                ))
                .signWith(key)
                .compact();
    }
}
