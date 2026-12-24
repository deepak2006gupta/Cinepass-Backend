package com.movie;

import java.nio.charset.StandardCharsets;

import javax.crypto.SecretKey;

import jakarta.annotation.PostConstruct;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import reactor.core.publisher.Mono;

@Component
public class JwtFilter implements GlobalFilter, Ordered {

    private static final Logger logger =
            LoggerFactory.getLogger(JwtFilter.class);

    @Value("${jwt.secret}")
    private String secret;

    private final TokenStatusValidator tokenStatusValidator;

    @Autowired
    public JwtFilter(TokenStatusValidator tokenStatusValidator) {
        this.tokenStatusValidator = tokenStatusValidator;
    }

    @PostConstruct
    public void validateSecret() {

        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                "JWT_SECRET environment variable is not configured"
            );
        }

        if (secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException(
                "JWT_SECRET must contain at least 32 bytes"
            );
        }
    }

    @Override
    public Mono<Void> filter(
            ServerWebExchange exchange,
            GatewayFilterChain chain) {

        ServerHttpRequest request = exchange.getRequest();

        String path = request.getURI().getPath();

        boolean isGet = HttpMethod.GET.equals(request.getMethod());

        boolean isAuthPath =
                path.equals("/users/register") ||
                path.equals("/users/login");

        boolean isCatalogPath =
                path.startsWith("/movies") ||
                path.startsWith("/shows") ||
                path.startsWith("/screens");

        if (isAuthPath || (isCatalogPath && isGet)) {
            return chain.filter(exchange);
        }

        String header = request.getHeaders()
                .getFirst("Authorization");

        if (header == null || !header.startsWith("Bearer ")) {
            logger.warn("JWT missing or invalid Authorization header: {}", path);
            return reject(exchange, HttpStatus.UNAUTHORIZED);
        }

        try {

            SecretKey key = Keys.hmacShaKeyFor(
                    secret.getBytes(StandardCharsets.UTF_8)
            );

            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(header.substring(7))
                    .getPayload();

            Object idClaim = claims.get("userId");
            String role = claims.get("role", String.class);

            if (idClaim == null || role == null || role.isBlank()) {
                logger.warn("JWT missing required claims: {}", path);
                return reject(exchange, HttpStatus.UNAUTHORIZED);
            }

            String userId = idClaim.toString();

            if (isCatalogPath && !"ADMIN".equals(role)) {
                return reject(exchange, HttpStatus.FORBIDDEN);
            }

            ServerHttpRequest newRequest = request.mutate()
                    .headers(headers -> {
                        headers.remove("X-User-Id");
                        headers.remove("X-User-Role");

                        headers.set("X-User-Id", userId);
                        headers.set("X-User-Role", role);
                    })
                    .build();

            return tokenStatusValidator.isCurrent(header)
                    .map(isCurrent -> isCurrent
                            ? TokenCheck.CURRENT : TokenCheck.REVOKED)
                    .onErrorResume(error -> {
                        logger.error(
                                "Unable to verify account status for path {}",
                                path);
                        return Mono.just(TokenCheck.UNAVAILABLE);
                    })
                    .flatMap(tokenCheck -> {
                        if (tokenCheck == TokenCheck.REVOKED) {
                            return reject(exchange, HttpStatus.UNAUTHORIZED);
                        }
                        if (tokenCheck == TokenCheck.UNAVAILABLE) {
                            return reject(exchange,
                                    HttpStatus.SERVICE_UNAVAILABLE);
                        }

                        return chain.filter(exchange.mutate()
                                .request(newRequest)
                                .build());
                    });

        } catch (Exception e) {

            logger.error(
                    "JWT validation failed for path {}: {}",
                    path,
                    e.getMessage(),
                    e
            );

            return reject(exchange, HttpStatus.UNAUTHORIZED);
        }
    }

    private Mono<Void> reject(
            ServerWebExchange exchange,
            HttpStatus status) {

        exchange.getResponse().setStatusCode(status);

        return exchange.getResponse().setComplete();
    }

    private enum TokenCheck {
        CURRENT,
        REVOKED,
        UNAVAILABLE
    }

    @Override
    public int getOrder() {
        return -1;
    }
}
