package com.movie.user;


import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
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

    // X-User-Id is added by the API Gateway after it validates the JWT
    @GetMapping("/users/profile")
    public User getProfile(@RequestHeader("X-User-Id") Long userId) {
        return service.getProfile(userId);
    }

    @PutMapping("/users/profile")
    public User updateProfile(@RequestHeader("X-User-Id") Long userId,
                              @RequestBody Map<String, String> body) {
        return service.updateProfile(userId, body);
    }

}
