package com.movie.user;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {

    User findByEmail(String email);

    boolean existsByEmail(String email);

    List<User> findByRole(String role);

    List<User> findByEnabled(boolean enabled);

    List<User> findByRoleAndEnabled(String role, boolean enabled);

}