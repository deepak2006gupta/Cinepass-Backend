
package com.movie.user;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@CrossOrigin
public class UserController {

    @Autowired
    UserService service;

    @PostMapping("/users/register")
    public User register(@RequestBody Map<String, String> body) {
        return service.register(body);
    }

    @PostMapping("/users/login")
    public Map<String, String> login(@RequestBody Map<String, String> body) {
        return Map.of("token", service.login(body));
    }

    // Internal endpoint called by the API Gateway to reject revoked tokens.
    @PostMapping("/internal/auth/validate")
    public ResponseEntity<Void> validateToken(
            @RequestHeader(value = "Authorization", required = false)
            String authorization) {
        if (!service.isTokenCurrent(authorization)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        return ResponseEntity.noContent().build();
    }

    // Get logged-in user's profile
    @GetMapping("/users/profile")
    public User getProfile(@RequestHeader("X-User-Id") Long userId) {
        return service.getProfile(userId);
    }

    // Update logged-in user's profile
    @PutMapping("/users/profile")
    public User updateProfile(
            @RequestHeader("X-User-Id") Long userId,
            @RequestBody Map<String, String> body) {

        return service.updateProfile(userId, body);
    }

    // Change password
    @PutMapping("/users/change-password")
    public User changePassword(
            @RequestHeader("X-User-Id") Long userId,
            @RequestBody Map<String, String> body) {

        return service.changePassword(userId, body);
    }

    // Deactivate logged-in user's account
    @DeleteMapping("/users/account")
    public User deactivateAccount(
            @RequestHeader("X-User-Id") Long userId) {

        return service.deactivateAccount(userId);
    }

    // Admin: Get all users
    @GetMapping("/admin/users")
    public List<User> getAllUsers(
            @RequestHeader("X-User-Role") String role) {

        return service.getAllUsers(role);
    }

    // Admin: Get user by ID
    @GetMapping("/admin/users/{id}")
    public User getUserById(
            @PathVariable Long id,
            @RequestHeader("X-User-Role") String role) {

        return service.getUserById(id, role);
    }

    // Admin: Enable or disable user account
    @PutMapping("/admin/users/{id}/status")
    public User updateUserStatus(
            @PathVariable Long id,
            @RequestParam boolean enabled,
            @RequestHeader("X-User-Role") String role) {

        return service.updateUserStatus(id, enabled, role);
    }

}
