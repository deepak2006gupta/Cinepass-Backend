package com.movie;

import java.time.Duration;

import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import reactor.core.publisher.Mono;

@Component
public class UserTokenStatusValidator implements TokenStatusValidator {

    private final WebClient webClient;

    public UserTokenStatusValidator(
            @LoadBalanced WebClient.Builder webClientBuilder) {
        this.webClient = webClientBuilder.build();
    }

    @Override
    public Mono<Boolean> isCurrent(String authorizationHeader) {
        return webClient.post()
                .uri("http://user-service/internal/auth/validate")
                .header(HttpHeaders.AUTHORIZATION, authorizationHeader)
                .exchangeToMono(response -> {
                    if (response.statusCode().is2xxSuccessful()) {
                        return response.releaseBody().thenReturn(true);
                    }

                    if (response.statusCode() == HttpStatus.UNAUTHORIZED
                            || response.statusCode() == HttpStatus.FORBIDDEN) {
                        return response.releaseBody().thenReturn(false);
                    }

                    return response.releaseBody().then(Mono.error(
                            new IllegalStateException(
                                    "User Service token check failed with status "
                                            + response.statusCode().value())));
                })
                .timeout(Duration.ofSeconds(2));
    }
}
