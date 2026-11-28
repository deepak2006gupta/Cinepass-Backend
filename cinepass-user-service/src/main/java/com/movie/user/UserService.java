package com.movie.user;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.Map;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

@Service
public class UserService {

    @Autowired
    UserRepository repo;

    @Value("${jwt.secret}")
	public
    String secret;

    BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    public User register(Map<String, String> body) {

        String name = body.get("name");
        String email = body.get("email");
        String password = body.get("password");

        if (name == null || email == null || password == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Name, email and password are required"
            );
        }

        name = name.trim();
        email = email.trim().toLowerCase();

        if (name.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Name cannot be empty"
            );
        }

        if (!email.matches("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$")) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Invalid email format"
            );
        }

        validatePassword(password);

        if (repo.existsByEmail(email)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Email already registered"
            );
        }

        User user = new User();
        user.setName(name);
        user.setEmail(email);
        user.setPasswordHash(encoder.encode(password));
        user.setRole("CUSTOMER");
        user.setEnabled(true);

        return repo.save(user);
    }

    public String login(Map<String, String> body) {

        String email = body.get("email");
        String password = body.get("password");

        if (email == null || password == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Email and password are required"
            );
        }

        email = email.trim().toLowerCase();

        User user = repo.findByEmail(email);

        if (user == null ||
                !encoder.matches(password, user.getPasswordHash())) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid email or password"
            );
        }

        if (!user.isEnabled()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Account is disabled"
            );
        }

        return createToken(user);
    }

    public User getProfile(Long userId) {

        return repo.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "User not found"
                ));
    }

    public User updateProfile(Long userId, Map<String, String> body) {

        User user = getProfile(userId);

        String name = body.get("name");
        String email = body.get("email");

        if (name != null) {

            name = name.trim();

            if (name.isEmpty()) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Name cannot be empty"
                );
            }

            user.setName(name);
        }

        if (email != null) {

            email = email.trim().toLowerCase();

            if (!email.matches("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$")) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Invalid email format"
                );
            }

            if (!email.equals(user.getEmail())
                    && repo.existsByEmail(email)) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Email already registered"
                );
            }

            user.setEmail(email);
        }

        return repo.save(user);
    }

    public User changePassword(Long userId, Map<String, String> body) {

        User user = getProfile(userId);

        String oldPassword = body.get("oldPassword");
        String newPassword = body.get("newPassword");

        if (oldPassword == null || newPassword == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Old password and new password are required"
            );
        }

        if (!encoder.matches(oldPassword, user.getPasswordHash())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Incorrect old password"
            );
        }

        if (oldPassword.equals(newPassword)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "New password must be different"
            );
        }

        validatePassword(newPassword);

        user.setPasswordHash(encoder.encode(newPassword));

        return repo.save(user);
    }

    public User deactivateAccount(Long userId) {

        User user = getProfile(userId);

        if ("ADMIN".equalsIgnoreCase(user.getRole())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Administrator account cannot be deactivated here"
            );
        }

        user.setEnabled(false);

        return repo.save(user);
    }

    public List<User> getAllUsers(String role) {

        requireAdmin(role);

        return repo.findAll();
    }

    public User getUserById(Long userId, String role) {

        requireAdmin(role);

        return getProfile(userId);
    }

    public User updateUserStatus(
            Long userId,
            boolean enabled,
            String role) {

        requireAdmin(role);

        User user = getProfile(userId);

        if ("ADMIN".equalsIgnoreCase(user.getRole()) && !enabled) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Administrator account cannot be disabled here"
            );
        }

        user.setEnabled(enabled);

        return repo.save(user);
    }

    private void requireAdmin(String role) {

        if (role == null || !"ADMIN".equalsIgnoreCase(role)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Administrator access required"
            );
        }
    }

    private void validatePassword(String password) {

        if (password.length() < 8
                || !password.matches(".*[A-Z].*")
                || !password.matches(".*[a-z].*")
                || !password.matches(".*[0-9].*")) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Password must contain at least 8 characters, "
                    + "one uppercase letter, one lowercase letter "
                    + "and one number"
            );
        }
    }

    // JWT access token valid for 24 hours

    String createToken(User user) {

        SecretKey key = Keys.hmacShaKeyFor(
                secret.getBytes(StandardCharsets.UTF_8)
        );

        return Jwts.builder()
                .subject(user.getEmail())
                .claim("userId", user.getUserId())
                .claim("role", user.getRole())
                .issuedAt(new Date())
                .expiration(new Date(
                        System.currentTimeMillis()
                        + 24 * 60 * 60 * 1000
                ))
                .signWith(key)
                .compact();
    }

}