
package com.movie.user;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import javax.crypto.SecretKey;

import jakarta.annotation.PostConstruct;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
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
                    "JWT_SECRET environment variable is not configured");
        }

        if (secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException(
                    "JWT_SECRET must contain at least 32 bytes");
        }
    }

    // REGISTER USER
    public User register(Map<String, String> body) {

        String name = body.get("name");
        String email = body.get("email");
        String password = body.get("password");

        if (name == null || name.isBlank()
                || email == null || email.isBlank()
                || password == null || password.isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "name, email and password are required");
        }

        name = name.trim();
        email = email.trim().toLowerCase();

        if (!email.matches("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$")) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid email format");
        }

        if (repo.findByEmail(email) != null) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Email already registered");
        }

        User user = new User();
        user.setName(name);
        user.setEmail(email);
        user.setPasswordHash(encoder.encode(password));
        user.setRole("CUSTOMER");
        user.setEnabled(true);

        return repo.save(user);
    }

    // LOGIN USER
    public String login(Map<String, String> body) {

        String email = body.get("email");
        String password = body.get("password");

        if (email == null || email.isBlank()
                || password == null || password.isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "email and password are required");
        }

        email = email.trim().toLowerCase();

        User user = repo.findByEmail(email);

        if (user == null
                || !encoder.matches(password, user.getPasswordHash())) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid email or password");
        }

        if (!user.isEnabled()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Account is disabled");
        }

        return createToken(user);
    }

    // GET USER PROFILE
    public User getProfile(Long userId) {

        return repo.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "User not found"));
    }

    // UPDATE USER PROFILE
    public User updateProfile(Long userId, Map<String, String> body) {

        User user = getProfile(userId);

        String name = body.get("name");
        String email = body.get("email");

        if (name != null) {

            name = name.trim();

            if (name.isEmpty()) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Name cannot be empty");
            }

            user.setName(name);
        }

        if (email != null) {

            email = email.trim().toLowerCase();

            if (email.isEmpty()) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Email cannot be empty");
            }

            if (!email.matches("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$")) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Invalid email format");
            }

            if (!email.equals(user.getEmail())) {
                if (repo.findByEmail(email) != null) {
                    throw new ResponseStatusException(
                            HttpStatus.CONFLICT,
                            "Email already registered");
                }

                user.setEmail(email);
                user.setTokenVersion(user.getTokenVersion() + 1);
            }
        }

        return repo.save(user);
    }

    // CHANGE PASSWORD
    public User changePassword(Long userId, Map<String, String> body) {

        User user = getProfile(userId);

        String oldPassword = body.get("oldPassword");
        String newPassword = body.get("newPassword");

        if (oldPassword == null || oldPassword.isBlank()
                || newPassword == null || newPassword.isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Old password and new password are required");
        }

        if (!encoder.matches(oldPassword, user.getPasswordHash())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Incorrect old password");
        }

        if (oldPassword.equals(newPassword)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "New password must be different");
        }

        user.setPasswordHash(encoder.encode(newPassword));
        user.setTokenVersion(user.getTokenVersion() + 1);

        return repo.save(user);
    }

    // DEACTIVATE ACCOUNT
    public User deactivateAccount(Long userId) {

        User user = getProfile(userId);

        if ("ADMIN".equalsIgnoreCase(user.getRole())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Administrator account cannot be deactivated here");
        }

        user.setEnabled(false);
        user.setTokenVersion(user.getTokenVersion() + 1);

        return repo.save(user);
    }

    // GET ALL USERS (ADMIN)
    public List<User> getAllUsers(String role) {

        requireAdmin(role);

        return repo.findAll();
    }

    // GET USER BY ID (ADMIN)
    public User getUserById(Long userId, String role) {

        requireAdmin(role);

        return getProfile(userId);
    }

    // UPDATE USER STATUS (ADMIN)
    public User updateUserStatus(
            Long userId,
            boolean enabled,
            String role) {

        requireAdmin(role);

        User user = getProfile(userId);

        if ("ADMIN".equalsIgnoreCase(user.getRole()) && !enabled) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Administrator account cannot be disabled here");
        }

        if (user.isEnabled() != enabled) {
            user.setEnabled(enabled);
            user.setTokenVersion(user.getTokenVersion() + 1);
        }

        return repo.save(user);
    }

    // ADMIN AUTHORIZATION
    private void requireAdmin(String role) {

        if (role == null || !"ADMIN".equalsIgnoreCase(role)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Administrator access required");
        }
    }

    /**
     * Confirms that a signed token still matches the current account state.
     * Used only by the API Gateway over the private service network.
     */
    public boolean isTokenCurrent(String authorizationHeader) {
        if (authorizationHeader == null
                || !authorizationHeader.startsWith("Bearer ")) {
            return false;
        }

        try {
            Claims claims = Jwts.parser()
                    .verifyWith(Keys.hmacShaKeyFor(
                            secret.getBytes(StandardCharsets.UTF_8)))
                    .build()
                    .parseSignedClaims(authorizationHeader.substring(7))
                    .getPayload();

            Object userIdClaim = claims.get("userId");
            Integer tokenVersion = claims.get("tokenVersion", Integer.class);
            if (!(userIdClaim instanceof Number userId)
                    || tokenVersion == null) {
                return false;
            }

            User user = repo.findById(userId.longValue()).orElse(null);
            return user != null
                    && user.isEnabled()
                    && Objects.equals(tokenVersion, user.getTokenVersion());
        } catch (JwtException | IllegalArgumentException exception) {
            return false;
        }
    }

    // GENERATE JWT (24 HOURS)
    String createToken(User user) {

        SecretKey key = Keys.hmacShaKeyFor(
                secret.getBytes(StandardCharsets.UTF_8));

        return Jwts.builder()
                .subject(user.getEmail())
                .claim("userId", user.getUserId())
                .claim("role", user.getRole())
                .claim("tokenVersion", user.getTokenVersion())
                .issuedAt(new Date())
                .expiration(new Date(
                        System.currentTimeMillis()
                        + 24 * 60 * 60 * 1000))
                .signWith(key)
                .compact();
    }
}
