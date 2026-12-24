package com.movie;

import reactor.core.publisher.Mono;

public interface TokenStatusValidator {

    Mono<Boolean> isCurrent(String authorizationHeader);
}
