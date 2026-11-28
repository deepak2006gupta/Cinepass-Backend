package com.movie;

import java.nio.charset.StandardCharsets;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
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

    @Value("${jwt.secret}")
	public
    String secret;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {

        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();
        boolean isGet = HttpMethod.GET.equals(request.getMethod());

        boolean isAuthPath = path.equals("/users/register") || path.equals("/users/login");
        boolean isCatalogPath = path.startsWith("/movies") || path.startsWith("/shows") || path.startsWith("/screens");
        boolean isReviewPath = path.startsWith("/reviews");
        boolean isAdminPath = path.startsWith("/admin");

        // public: register, login, browsing movies / shows / seat map, reading reviews
        if (isAuthPath || ((isCatalogPath || isReviewPath) && isGet)) {
            return chain.filter(exchange);
        }

        // everything else needs a valid JWT
        String header = request.getHeaders().getFirst("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            return reject(exchange, HttpStatus.UNAUTHORIZED);
        }

        try {
            SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
            Claims claims = Jwts.parser().verifyWith(key).build()
                    .parseSignedClaims(header.substring(7)).getPayload();

            String userId = claims.get("userId").toString();
            String role = claims.get("role", String.class);

            // adding / changing movies, shows, screens is admin only
            if (isCatalogPath && !"ADMIN".equals(role)) {
                return reject(exchange, HttpStatus.FORBIDDEN);
            }

            // everything under /admin (user management, analytics) is admin only
            if (isAdminPath && !"ADMIN".equals(role)) {
                return reject(exchange, HttpStatus.FORBIDDEN);
            }

            // pass the logged-in user to the services as headers
            ServerHttpRequest newRequest = request.mutate()
                    .headers(h -> {
                        h.set("X-User-Id", userId);
                        h.set("X-User-Role", role);
                    })
                    .build();

            return chain.filter(exchange.mutate().request(newRequest).build());

        } catch (Exception e) {
            return reject(exchange, HttpStatus.UNAUTHORIZED);
        }
    }

    Mono<Void> reject(ServerWebExchange exchange, HttpStatus status) {
        exchange.getResponse().setStatusCode(status);
        return exchange.getResponse().setComplete();
    }

    @Override
    public int getOrder() {
        return -1;
    }

}
