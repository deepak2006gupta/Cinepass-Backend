package com.movie.demo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import com.movie.user.User;
import com.movie.user.UserRepository;
import com.movie.user.UserService;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UserServiceTest {

    static final String SECRET =
            "cinepass-ps003-jwt-secret-key-change-me-0123456789";

    @Mock
    UserRepository repo;

    @InjectMocks
    UserService service;

    @BeforeEach
    void setUp() {
        service.secret = SECRET;
    }

    private static Map<String, String> map(String... kv) {
        Map<String, String> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put(kv[i], kv[i + 1]);
        }
        return m;
    }

    private static User user(Long id, String name, String email) {
        User u = new User();
        u.setUserId(id);
        u.setName(name);
        u.setEmail(email);
        u.setRole("CUSTOMER");
        u.setPasswordHash(
                new BCryptPasswordEncoder().encode("secret1"));
        return u;
    }

    private static void assertStatus(
            ResponseStatusException ex, int status, String reason) {
        assertEquals(status, ex.getStatusCode().value());
        assertEquals(reason, ex.getReason());
    }

    private static Claims parse(String token) {
        SecretKey key = Keys.hmacShaKeyFor(
                SECRET.getBytes(StandardCharsets.UTF_8));

        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    @Test
    void register_success_hashesPasswordAndAssignsCustomerRole() {
        when(repo.findByEmail("a@b.com")).thenReturn(null);
        when(repo.save(any(User.class)))
                .thenAnswer(i -> i.getArgument(0));

        User saved = service.register(map(
                "name", "Alice",
                "email", "a@b.com",
                "password", "secret1"));

        assertEquals("Alice", saved.getName());
        assertEquals("a@b.com", saved.getEmail());
        assertEquals("CUSTOMER", saved.getRole());
        assertNotEquals("secret1", saved.getPasswordHash());

        assertTrue(new BCryptPasswordEncoder().matches(
                "secret1", saved.getPasswordHash()));
    }

    @Test
    void register_missingName_returns400() {
        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.register(map(
                        "email", "a@b.com",
                        "password", "secret1")));

        assertStatus(ex, 400,
                "name, email and password are required");
        verify(repo, never()).save(any());
    }

    @Test
    void register_missingEmail_returns400() {
        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.register(map(
                        "name", "Alice",
                        "password", "secret1")));

        assertStatus(ex, 400,
                "name, email and password are required");
    }

    @Test
    void register_missingPassword_returns400() {
        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.register(map(
                        "name", "Alice",
                        "email", "a@b.com")));

        assertStatus(ex, 400,
                "name, email and password are required");
    }

    @Test
    void register_emptyBody_returns400() {
        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.register(new HashMap<>()));

        assertEquals(400, ex.getStatusCode().value());
    }

    @Test
    void register_duplicateEmail_returns409AndDoesNotSave() {
        when(repo.findByEmail("a@b.com"))
                .thenReturn(user(1L, "Existing", "a@b.com"));

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.register(map(
                        "name", "Alice",
                        "email", "a@b.com",
                        "password", "secret1")));

        assertStatus(ex, 409, "Email already registered");
        verify(repo, never()).save(any());
    }

    @Test
    void login_success_returnsSignedJwtWithExpectedClaims() {
        User u = user(7L, "Alice", "a@b.com");
        when(repo.findByEmail("a@b.com")).thenReturn(u);

        String token = service.login(map(
                "email", "a@b.com",
                "password", "secret1"));

        assertNotNull(token);

        Claims claims = parse(token);
        assertEquals("a@b.com", claims.getSubject());
        assertEquals(7L,
                ((Number) claims.get("userId")).longValue());
        assertEquals("CUSTOMER",
                claims.get("role", String.class));
    }

    @Test
    void login_token_expiresAfter24Hours() {
        when(repo.findByEmail("a@b.com"))
                .thenReturn(user(7L, "Alice", "a@b.com"));

        Claims claims = parse(service.login(map(
                "email", "a@b.com",
                "password", "secret1")));

        long diff = claims.getExpiration().getTime()
                - claims.getIssuedAt().getTime();

        assertTrue(
                Math.abs(diff - 24L * 60 * 60 * 1000) <= 1000,
                "token must live ~24h but was " + diff + "ms");
    }

    @Test
    void login_token_cannotBeVerifiedWithAnotherSecret() {
        when(repo.findByEmail("a@b.com"))
                .thenReturn(user(7L, "Alice", "a@b.com"));

        String token = service.login(map(
                "email", "a@b.com",
                "password", "secret1"));

        SecretKey other = Keys.hmacShaKeyFor(
                "a-completely-different-secret-key-1234567890"
                        .getBytes(StandardCharsets.UTF_8));

        assertThrows(JwtException.class,
                () -> Jwts.parser()
                        .verifyWith(other)
                        .build()
                        .parseSignedClaims(token));
    }

    @Test
    void login_adminRoleIsCarriedInToken() {
        User admin = user(1L, "Admin", "admin@cinepass.com");
        admin.setRole("ADMIN");

        when(repo.findByEmail("admin@cinepass.com"))
                .thenReturn(admin);

        Claims claims = parse(service.login(map(
                "email", "admin@cinepass.com",
                "password", "secret1")));

        assertEquals("ADMIN", claims.get("role", String.class));
    }

    @Test
    void login_missingEmail_returns400() {
        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.login(map("password", "secret1")));

        assertStatus(ex, 400, "email and password are required");
    }

    @Test
    void login_missingPassword_returns400() {
        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.login(map("email", "a@b.com")));

        assertStatus(ex, 400, "email and password are required");
    }

    @Test
    void login_unknownEmail_returns401() {
        when(repo.findByEmail("nobody@b.com")).thenReturn(null);

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.login(map(
                        "email", "nobody@b.com",
                        "password", "secret1")));

        assertStatus(ex, 401, "Invalid email or password");
    }

    @Test
    void login_wrongPassword_returns401() {
        when(repo.findByEmail("a@b.com"))
                .thenReturn(user(7L, "Alice", "a@b.com"));

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.login(map(
                        "email", "a@b.com",
                        "password", "WRONG")));

        assertStatus(ex, 401, "Invalid email or password");
    }

    @Test
    void login_unknownEmailAndWrongPassword_giveSameMessage_noUserEnumeration() {
        when(repo.findByEmail("a@b.com"))
                .thenReturn(user(7L, "Alice", "a@b.com"));
        when(repo.findByEmail("x@b.com")).thenReturn(null);

        ResponseStatusException wrongPw = assertThrows(
                ResponseStatusException.class,
                () -> service.login(map(
                        "email", "a@b.com",
                        "password", "bad")));

        ResponseStatusException noUser = assertThrows(
                ResponseStatusException.class,
                () -> service.login(map(
                        "email", "x@b.com",
                        "password", "bad")));

        assertEquals(wrongPw.getReason(), noUser.getReason());
        assertEquals(wrongPw.getStatusCode(), noUser.getStatusCode());
    }

    @Test
    void getProfile_found_returnsUser() {
        User u = user(3L, "Alice", "a@b.com");
        when(repo.findById(3L)).thenReturn(Optional.of(u));

        assertSame(u, service.getProfile(3L));
    }

    @Test
    void getProfile_notFound_returns404() {
        when(repo.findById(99L)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.getProfile(99L));

        assertStatus(ex, 404, "User not found");
    }

    @Test
    void updateProfile_nameOnly_updatesName() {
        User u = user(3L, "Alice", "a@b.com");
        when(repo.findById(3L)).thenReturn(Optional.of(u));
        when(repo.save(any(User.class)))
                .thenAnswer(i -> i.getArgument(0));

        User result = service.updateProfile(
                3L, map("name", "Alicia"));

        assertEquals("Alicia", result.getName());
        assertEquals("a@b.com", result.getEmail());
        verify(repo, never()).findByEmail(any());
    }

    @Test
    void updateProfile_newFreeEmail_updatesEmail() {
        User u = user(3L, "Alice", "a@b.com");
        when(repo.findById(3L)).thenReturn(Optional.of(u));
        when(repo.findByEmail("new@b.com")).thenReturn(null);
        when(repo.save(any(User.class)))
                .thenAnswer(i -> i.getArgument(0));

        User result = service.updateProfile(
                3L, map("email", "new@b.com"));

        assertEquals("new@b.com", result.getEmail());
        assertEquals("Alice", result.getName());
    }

    @Test
    void updateProfile_emailAlreadyUsedByAnotherUser_returns409() {
        User u = user(3L, "Alice", "a@b.com");
        when(repo.findById(3L)).thenReturn(Optional.of(u));
        when(repo.findByEmail("taken@b.com"))
                .thenReturn(user(8L, "Bob", "taken@b.com"));

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.updateProfile(
                        3L, map("email", "taken@b.com")));

        assertStatus(ex, 409, "Email already registered");
        verify(repo, never()).save(any());
    }

    @Test
    void updateProfile_sameEmail_skipsUniquenessCheck() {
        User u = user(3L, "Alice", "a@b.com");
        when(repo.findById(3L)).thenReturn(Optional.of(u));
        when(repo.save(any(User.class)))
                .thenAnswer(i -> i.getArgument(0));

        service.updateProfile(3L, map("email", "a@b.com"));

        verify(repo, never()).findByEmail(any());
    }

    @Test
    void updateProfile_emptyBody_changesNothingButStillSaves() {
        User u = user(3L, "Alice", "a@b.com");
        when(repo.findById(3L)).thenReturn(Optional.of(u));
        when(repo.save(any(User.class)))
                .thenAnswer(i -> i.getArgument(0));

        User result = service.updateProfile(3L, new HashMap<>());

        assertEquals("Alice", result.getName());
        assertEquals("a@b.com", result.getEmail());
    }

    @Test
    void updateProfile_cannotChangeRoleOrPassword() {
        User u = user(3L, "Alice", "a@b.com");
        String originalHash = u.getPasswordHash();

        when(repo.findById(3L)).thenReturn(Optional.of(u));
        when(repo.save(any(User.class)))
                .thenAnswer(i -> i.getArgument(0));

        User result = service.updateProfile(
                3L, map("role", "ADMIN", "passwordHash", "hacked"));

        assertEquals("CUSTOMER", result.getRole());
        assertEquals(originalHash, result.getPasswordHash());
    }

    @Test
    void updateProfile_unknownUser_returns404() {
        when(repo.findById(99L)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.updateProfile(99L, map("name", "X")));

        assertEquals(404, ex.getStatusCode().value());
    }
}