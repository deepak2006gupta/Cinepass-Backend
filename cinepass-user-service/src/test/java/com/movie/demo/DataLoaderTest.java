package com.movie.demo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import com.movie.user.DataLoader;
import com.movie.user.User;
import com.movie.user.UserRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DataLoaderTest {

    @Mock
    UserRepository repo;

    @InjectMocks
    DataLoader loader;

    @Test
    void run_createsDefaultAdmin_whenMissing() {
        when(repo.findByEmail("admin@cinepass.com")).thenReturn(null);

        loader.run();

        ArgumentCaptor<User> captor =
                ArgumentCaptor.forClass(User.class);

        verify(repo).save(captor.capture());

        User admin = captor.getValue();

        assertEquals("Admin", admin.getName());
        assertEquals("admin@cinepass.com", admin.getEmail());
        assertEquals("ADMIN", admin.getRole());

        assertTrue(new BCryptPasswordEncoder().matches(
                "admin123", admin.getPasswordHash()));
    }

    @Test
    void run_doesNothing_whenAdminAlreadyExists() {
        when(repo.findByEmail("admin@cinepass.com"))
                .thenReturn(new User());

        loader.run();

        verify(repo, never()).save(any());
    }

    @Test
    void run_isIdempotent_secondRunDoesNotCreateSecondAdmin() {
        when(repo.findByEmail("admin@cinepass.com"))
                .thenReturn(null)
                .thenReturn(new User());

        loader.run();
        loader.run();

        verify(repo).save(any(User.class));
    }
}