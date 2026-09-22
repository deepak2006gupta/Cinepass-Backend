package com.movie.user;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class DataLoader implements CommandLineRunner {

    @Autowired
    UserRepository repo;

    @Override
    public void run(String... args) {

        if (repo.findByEmail("admin@cinepass.com") == null) {
            User admin = new User();
            admin.setName("Admin");
            admin.setEmail("admin@cinepass.com");
            admin.setPasswordHash(new BCryptPasswordEncoder().encode("admin123"));
            admin.setRole("ADMIN");
            repo.save(admin);
        }
    }

}
