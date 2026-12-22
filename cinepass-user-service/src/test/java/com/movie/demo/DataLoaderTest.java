package com.movie.demo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import com.movie.user.DataLoader;
import com.movie.user.User;
import com.movie.user.UserRepository;

@ExtendWith(MockitoExtension.class)
class DataLoaderTest {

    private static final String ADMIN_EMAIL = "owner@example.com";
    private static final String ADMIN_PASSWORD = "a-strong-test-password";

    @Mock
    UserRepository repo;

    @Test
    void run_doesNothing_whenBootstrapCredentialsAreNotConfigured() {
        DataLoader loader = new DataLoader(repo, "", "");

        loader.run();

        verify(repo, never()).save(any());
        verify(repo, never()).existsByEmail(any());
    }

    @Test
    void run_rejectsPartialBootstrapCredentials() {
        DataLoader loader = new DataLoader(repo, ADMIN_EMAIL, "");

        assertThrows(IllegalStateException.class, loader::run);

        verify(repo, never()).save(any());
    }

    @Test
    void run_createsAdminFromConfiguredCredentials_whenMissing() {
        when(repo.existsByEmail(ADMIN_EMAIL)).thenReturn(false);
        DataLoader loader = new DataLoader(
                repo, " Owner@Example.com ", ADMIN_PASSWORD);

        loader.run();

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(repo).save(captor.capture());

        User admin = captor.getValue();
        assertEquals("Administrator", admin.getName());
        assertEquals(ADMIN_EMAIL, admin.getEmail());
        assertEquals("ADMIN", admin.getRole());
        assertTrue(new BCryptPasswordEncoder().matches(
                ADMIN_PASSWORD, admin.getPasswordHash()));
    }

    @Test
    void run_doesNotReplaceExistingAdmin() {
        when(repo.existsByEmail(ADMIN_EMAIL)).thenReturn(true);
        DataLoader loader = new DataLoader(
                repo, ADMIN_EMAIL, ADMIN_PASSWORD);

        loader.run();

        verify(repo, never()).save(any());
    }

    @Test
    void run_rejectsShortBootstrapPassword() {
        DataLoader loader = new DataLoader(repo, ADMIN_EMAIL, "short");

        assertThrows(IllegalStateException.class, loader::run);

        verify(repo, never()).save(any());
    }
}
