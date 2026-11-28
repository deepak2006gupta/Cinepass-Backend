package com.movie.demo;

import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import com.movie.user.User;
import com.movie.user.UserController;
import com.movie.user.UserService;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UserControllerTest {

    @Mock
    UserService service;

    @InjectMocks
    UserController controller;

    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    private static User user() {
        User u = new User();
        u.setUserId(5L);
        u.setName("Alice");
        u.setEmail("a@b.com");
        u.setRole("CUSTOMER");
        u.setPasswordHash("$2a$10$secrethash");
        return u;
    }

    @Test
    void register_returnsUser_andNeverExposesPasswordHash() throws Exception {
        when(service.register(anyMap())).thenReturn(user());

        mvc.perform(post("/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Alice\",\"email\":\"a@b.com\",\"password\":\"secret1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(5))
                .andExpect(jsonPath("$.email").value("a@b.com"))
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void register_duplicateEmail_propagates409() throws Exception {
        when(service.register(anyMap()))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.CONFLICT, "Email already registered"));

        mvc.perform(post("/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Alice\",\"email\":\"a@b.com\",\"password\":\"secret1\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void register_missingFields_propagates400() throws Exception {
        when(service.register(anyMap()))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "name, email and password are required"));

        mvc.perform(post("/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@b.com\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void register_malformedJson_returns400() throws Exception {
        mvc.perform(post("/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not-json"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void register_noBody_returns400() throws Exception {
        mvc.perform(post("/users/register")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());
    }

    @Test
    void login_returnsTokenWrappedInJson() throws Exception {
        when(service.login(anyMap())).thenReturn("jwt-token-123");

        mvc.perform(post("/users/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@b.com\",\"password\":\"secret1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("jwt-token-123"));
    }

    @Test
    void login_badCredentials_propagates401() throws Exception {
        when(service.login(anyMap()))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Invalid email or password"));

        mvc.perform(post("/users/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@b.com\",\"password\":\"bad\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void getProfile_usesXUserIdHeader() throws Exception {
        when(service.getProfile(5L)).thenReturn(user());

        mvc.perform(get("/users/profile")
                        .header("X-User-Id", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Alice"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        verify(service).getProfile(5L);
    }

    @Test
    void getProfile_missingHeader_returns400() throws Exception {
        mvc.perform(get("/users/profile"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getProfile_nonNumericHeader_returns400() throws Exception {
        mvc.perform(get("/users/profile")
                        .header("X-User-Id", "abc"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getProfile_unknownUser_propagates404() throws Exception {
        when(service.getProfile(99L))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "User not found"));

        mvc.perform(get("/users/profile")
                        .header("X-User-Id", "99"))
                .andExpect(status().isNotFound());
    }

    @Test
    void updateProfile_passesHeaderAndBodyToService() throws Exception {
        User updated = user();
        updated.setName("Alicia");

        when(service.updateProfile(eq(5L), anyMap()))
                .thenReturn(updated);

        mvc.perform(put("/users/profile")
                        .header("X-User-Id", "5")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Alicia\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Alicia"));
    }

    @Test
    void updateProfile_emailConflict_propagates409() throws Exception {
        when(service.updateProfile(eq(5L), anyMap()))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.CONFLICT, "Email already registered"));

        mvc.perform(put("/users/profile")
                        .header("X-User-Id", "5")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"taken@b.com\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void updateProfile_missingHeader_returns400() throws Exception {
        mvc.perform(put("/users/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\"}"))
                .andExpect(status().isBadRequest());
    }
}