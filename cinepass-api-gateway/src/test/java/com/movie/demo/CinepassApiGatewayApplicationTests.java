
package com.movie.demo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ServerWebExchange;

import com.movie.JwtFilter;
import com.movie.TokenStatusValidator;

import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import reactor.core.publisher.Mono;

class JwtFilterTest {

    static final String SECRET =
            "cinepass-ps003-jwt-secret-key-change-me-0123456789";

    static final String OTHER_SECRET =
            "an-entirely-different-secret-key-for-testing-9876543210";

    JwtFilter filter;
    GatewayFilterChain chain;
    TokenStatusValidator tokenStatusValidator;

    @BeforeEach
    void setUp() {
        tokenStatusValidator = mock(TokenStatusValidator.class);
        when(tokenStatusValidator.isCurrent(anyString()))
                .thenReturn(Mono.just(true));
        filter = new JwtFilter(tokenStatusValidator);

        // Inject the test secret into the private field
        ReflectionTestUtils.setField(filter, "secret", SECRET);

        chain = mock(GatewayFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());
    }

    private static Date inOneHour() {
        return new Date(System.currentTimeMillis() + 3600_000);
    }

    private static String token(
            String secret, Object userId, String role, Date expiry) {

        JwtBuilder b = Jwts.builder()
                .subject("user@cinepass.com")
                .claim("role", role)
                .issuedAt(new Date())
                .expiration(expiry);

        if (userId != null) {
            b.claim("userId", userId);
        }

        return b.signWith(
                Keys.hmacShaKeyFor(
                        secret.getBytes(StandardCharsets.UTF_8)
                )
        ).compact();
    }

    private static String customerToken() {
        return token(SECRET, 7L, "CUSTOMER", inOneHour());
    }

    private static String adminToken() {
        return token(SECRET, 1L, "ADMIN", inOneHour());
    }

    private static MockServerWebExchange exchange(
            HttpMethod method, String path, String authHeader) {

        MockServerHttpRequest.BaseBuilder<?> b =
                MockServerHttpRequest.method(method, path);

        if (authHeader != null) {
            b.header(HttpHeaders.AUTHORIZATION, authHeader);
        }

        return MockServerWebExchange.from(b.build());
    }

    private void run(MockServerWebExchange ex) {
        filter.filter(ex, chain).block();
    }

    private void assertRejected(
            MockServerWebExchange ex, int expectedStatus) {

        assertEquals(expectedStatus, ex.getResponse().getStatusCode().value());
        verify(chain, never()).filter(any());
    }

    private ServerWebExchange assertForwarded(
            MockServerWebExchange original) {

        ArgumentCaptor<ServerWebExchange> captor =
                ArgumentCaptor.forClass(ServerWebExchange.class);

        verify(chain).filter(captor.capture());

        assertNull(original.getResponse().getStatusCode(),
                "a forwarded request must not be given an error status");

        return captor.getValue();
    }

    // Public endpoints

    @Test
    void register_isPublic() {
        MockServerWebExchange ex =
                exchange(HttpMethod.POST, "/users/register", null);

        run(ex);
        assertSame(ex, assertForwarded(ex));
    }

    @Test
    void login_isPublic() {
        MockServerWebExchange ex =
                exchange(HttpMethod.POST, "/users/login", null);

        run(ex);
        assertSame(ex, assertForwarded(ex));
    }

    @Test
    void browsingMovies_GET_isPublic() {
        MockServerWebExchange ex =
                exchange(HttpMethod.GET, "/movies", null);

        run(ex);
        assertForwarded(ex);
    }

    @Test
    void browsingSingleMovie_GET_isPublic() {
        MockServerWebExchange ex =
                exchange(HttpMethod.GET, "/movies/3", null);

        run(ex);
        assertForwarded(ex);
    }

    @Test
    void browsingShows_GET_isPublic() {
        MockServerWebExchange ex =
                exchange(HttpMethod.GET, "/shows", null);

        run(ex);
        assertForwarded(ex);
    }

    @Test
    void seatMap_GET_isPublic() {
        MockServerWebExchange ex =
                exchange(HttpMethod.GET, "/shows/1/seats", null);

        run(ex);
        assertForwarded(ex);
    }

    @Test
    void screens_GET_isPublic() {
        MockServerWebExchange ex =
                exchange(HttpMethod.GET, "/screens", null);

        run(ex);
        assertForwarded(ex);
    }

    // Protected endpoints: missing or invalid token

    @Test
    void profile_withoutToken_returns401() {
        MockServerWebExchange ex =
                exchange(HttpMethod.GET, "/users/profile", null);

        run(ex);
        assertRejected(ex, 401);
    }

    @Test
    void createBooking_withoutToken_returns401() {
        MockServerWebExchange ex =
                exchange(HttpMethod.POST, "/bookings", null);

        run(ex);
        assertRejected(ex, 401);
    }

    @Test
    void getBooking_GET_withoutToken_returns401_bookingsAreNeverPublic() {
        MockServerWebExchange ex =
                exchange(HttpMethod.GET, "/bookings/5", null);

        run(ex);
        assertRejected(ex, 401);
    }

    @Test
    void addMovie_POST_withoutToken_returns401() {
        MockServerWebExchange ex =
                exchange(HttpMethod.POST, "/movies", null);

        run(ex);
        assertRejected(ex, 401);
    }

    @Test
    void authorizationHeaderWithoutBearerPrefix_returns401() {
        MockServerWebExchange ex =
                exchange(HttpMethod.GET, "/users/profile", "Basic abc123");

        run(ex);
        assertRejected(ex, 401);
    }

    @Test
    void rawTokenWithoutBearerPrefix_returns401() {
        MockServerWebExchange ex =
                exchange(HttpMethod.GET, "/users/profile", customerToken());

        run(ex);
        assertRejected(ex, 401);
    }

    @Test
    void garbageToken_returns401() {
        MockServerWebExchange ex =
                exchange(HttpMethod.GET, "/users/profile", "Bearer not.a.jwt");

        run(ex);
        assertRejected(ex, 401);
    }

    @Test
    void emptyBearerToken_returns401() {
        MockServerWebExchange ex =
                exchange(HttpMethod.GET, "/users/profile", "Bearer ");

        run(ex);
        assertRejected(ex, 401);
    }

    @Test
    void tokenSignedWithWrongSecret_returns401() {
        String forged = token(
                OTHER_SECRET, 7L, "ADMIN", inOneHour());

        MockServerWebExchange ex =
                exchange(HttpMethod.GET, "/users/profile", "Bearer " + forged);

        run(ex);
        assertRejected(ex, 401);
    }

    @Test
    void expiredToken_returns401() {
        String expired = token(
                SECRET,
                7L,
                "CUSTOMER",
                new Date(System.currentTimeMillis() - 60_000)
        );

        MockServerWebExchange ex =
                exchange(HttpMethod.GET, "/users/profile", "Bearer " + expired);

        run(ex);
        assertRejected(ex, 401);
    }

    @Test
    void tokenMissingUserIdClaim_returns401() {
        String noUserId = token(
                SECRET, null, "CUSTOMER", inOneHour());

        MockServerWebExchange ex =
                exchange(HttpMethod.GET, "/users/profile", "Bearer " + noUserId);

        run(ex);
        assertRejected(ex, 401);
    }

    @Test
    void unsignedToken_returns401() {
        String unsigned = Jwts.builder()
                .subject("x")
                .claim("userId", 1L)
                .claim("role", "ADMIN")
                .compact();

        MockServerWebExchange ex =
                exchange(HttpMethod.GET, "/users/profile", "Bearer " + unsigned);

        run(ex);
        assertRejected(ex, 401);
    }

    // Valid token: forward request with identity headers

    @Test
    void validCustomerToken_forwardsRequestWithUserHeaders() {
        MockServerWebExchange ex =
                exchange(HttpMethod.GET, "/users/profile",
                        "Bearer " + customerToken());

        run(ex);

        ServerWebExchange forwarded = assertForwarded(ex);

        assertEquals("7",
                forwarded.getRequest().getHeaders().getFirst("X-User-Id"));

        assertEquals("CUSTOMER",
                forwarded.getRequest().getHeaders().getFirst("X-User-Role"));
    }

    @Test
    void revokedCustomerToken_returns401() {
        String authorization = "Bearer " + customerToken();
        when(tokenStatusValidator.isCurrent(authorization))
                .thenReturn(Mono.just(false));
        MockServerWebExchange ex = exchange(
                HttpMethod.GET, "/users/profile", authorization);

        run(ex);

        assertRejected(ex, 401);
    }

    @Test
    void userServiceUnavailable_returns503() {
        when(tokenStatusValidator.isCurrent(anyString()))
                .thenReturn(Mono.error(new IllegalStateException("offline")));
        MockServerWebExchange ex = exchange(
                HttpMethod.GET, "/users/profile",
                "Bearer " + customerToken());

        run(ex);

        assertRejected(ex, 503);
    }

    @Test
    void customer_canCreateBooking() {
        MockServerWebExchange ex =
                exchange(HttpMethod.POST, "/bookings",
                        "Bearer " + customerToken());

        run(ex);

        ServerWebExchange forwarded = assertForwarded(ex);

        assertEquals("7",
                forwarded.getRequest().getHeaders().getFirst("X-User-Id"));
    }

    @Test
    void customer_canCancelBooking_DELETE() {
        MockServerWebExchange ex =
                exchange(HttpMethod.DELETE, "/bookings/5",
                        "Bearer " + customerToken());

        run(ex);
        assertForwarded(ex);
    }

    @Test
    void customer_canUpdateProfile_PUT() {
        MockServerWebExchange ex =
                exchange(HttpMethod.PUT, "/users/profile",
                        "Bearer " + customerToken());

        run(ex);
        assertForwarded(ex);
    }

    @Test
    void clientCannotSpoofIdentityHeaders_filterOverwritesThem() {
        MockServerHttpRequest request =
                MockServerHttpRequest.get("/users/profile")
                        .header(HttpHeaders.AUTHORIZATION,
                                "Bearer " + customerToken())
                        .header("X-User-Id", "1")
                        .header("X-User-Role", "ADMIN")
                        .build();

        MockServerWebExchange ex = MockServerWebExchange.from(request);

        run(ex);

        ServerWebExchange forwarded = assertForwarded(ex);

        assertEquals("7",
                forwarded.getRequest().getHeaders().getFirst("X-User-Id"));

        assertEquals("CUSTOMER",
                forwarded.getRequest().getHeaders().getFirst("X-User-Role"));

        assertEquals(1,
                forwarded.getRequest().getHeaders().get("X-User-Id").size());
    }

    // Admin-only catalog changes

    @Test
    void customer_cannotAddMovie_returns403() {
        MockServerWebExchange ex =
                exchange(HttpMethod.POST, "/movies",
                        "Bearer " + customerToken());

        run(ex);
        assertRejected(ex, 403);
    }

    @Test
    void customer_cannotUpdateMovie_returns403() {
        MockServerWebExchange ex =
                exchange(HttpMethod.PUT, "/movies/1",
                        "Bearer " + customerToken());

        run(ex);
        assertRejected(ex, 403);
    }

    @Test
    void customer_cannotDeleteMovie_returns403() {
        MockServerWebExchange ex =
                exchange(HttpMethod.DELETE, "/movies/1",
                        "Bearer " + customerToken());

        run(ex);
        assertRejected(ex, 403);
    }

    @Test
    void customer_cannotAddShow_returns403() {
        MockServerWebExchange ex =
                exchange(HttpMethod.POST, "/shows",
                        "Bearer " + customerToken());

        run(ex);
        assertRejected(ex, 403);
    }

    @Test
    void customer_cannotLockSeatsDirectlyThroughGateway_returns403() {
        MockServerWebExchange ex = exchange(
                HttpMethod.PUT,
                "/shows/1/seats/A1/lock",
                "Bearer " + customerToken()
        );

        run(ex);
        assertRejected(ex, 403);
    }

    @Test
    void customer_cannotAddScreen_returns403() {
        MockServerWebExchange ex =
                exchange(HttpMethod.POST, "/screens",
                        "Bearer " + customerToken());

        run(ex);
        assertRejected(ex, 403);
    }

    @Test
    void admin_canAddMovie() {
        MockServerWebExchange ex =
                exchange(HttpMethod.POST, "/movies",
                        "Bearer " + adminToken());

        run(ex);

        ServerWebExchange forwarded = assertForwarded(ex);

        assertEquals("1",
                forwarded.getRequest().getHeaders().getFirst("X-User-Id"));

        assertEquals("ADMIN",
                forwarded.getRequest().getHeaders().getFirst("X-User-Role"));
    }

    @Test
    void admin_canDeleteMovie() {
        MockServerWebExchange ex =
                exchange(HttpMethod.DELETE, "/movies/1",
                        "Bearer " + adminToken());

        run(ex);
        assertForwarded(ex);
    }

    @Test
    void admin_canAddShowAndScreen() {
        MockServerWebExchange show =
                exchange(HttpMethod.POST, "/shows",
                        "Bearer " + adminToken());

        run(show);

        MockServerWebExchange screen =
                exchange(HttpMethod.POST, "/screens",
                        "Bearer " + adminToken());

        run(screen);

        verify(chain, org.mockito.Mockito.times(2)).filter(any());
    }

    @Test
    void invalidTokenOnPublicGet_isStillAllowed_becausePublicPathsSkipAuth() {
        MockServerWebExchange ex =
                exchange(HttpMethod.GET, "/movies", "Bearer garbage");

        run(ex);
        assertForwarded(ex);
    }

    // Filter ordering

    @Test
    void filterRunsBeforeRoutingFilters_orderIsMinusOne() {
        assertEquals(-1, filter.getOrder());
    }
}
