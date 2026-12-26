package com.crm_microservices.gateway.exception;

import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.cloud.gateway.support.NotFoundException;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.Map;
import java.io.IOException;
import java.util.concurrent.TimeoutException;

@Configuration
@Order(-1)
@RequiredArgsConstructor
public class GlobalErrorHandler implements ErrorWebExceptionHandler {
    private final ObjectMapper objectMapper;

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
        ServerHttpResponse response = exchange.getResponse();
        if (response.isCommitted()) {
            return Mono.error(ex);
        }
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        if (ex instanceof NotFoundException) {
            response.setStatusCode(HttpStatus.SERVICE_UNAVAILABLE);
            return writeError(response, "Service unavailable");
        }

        if (ex instanceof ResponseStatusException) {
            response.setStatusCode(((ResponseStatusException) ex).getStatusCode());
            String reason = ((ResponseStatusException) ex).getReason();
            return writeError(response, reason != null ? reason : "Request failed");
        }

        if (hasCause(ex, TimeoutException.class)
                || hasCause(ex, io.netty.handler.timeout.TimeoutException.class)) {
            response.setStatusCode(HttpStatus.GATEWAY_TIMEOUT);
            return writeError(response, "Upstream service timed out");
        }
        if (hasCause(ex, IOException.class)) {
            response.setStatusCode(HttpStatus.SERVICE_UNAVAILABLE);
            return writeError(response, "Upstream service unavailable");
        }

        response.setStatusCode(HttpStatus.INTERNAL_SERVER_ERROR);
        return writeError(response, "Internal Server Error");
    }

    private Mono<Void> writeError(ServerHttpResponse response, String message) {
        return Mono.fromCallable(() -> objectMapper.writeValueAsBytes(Map.of("error", message)))
                .flatMap(bytes -> response.writeWith(Mono.just(response.bufferFactory().wrap(bytes))));
    }

    private boolean hasCause(Throwable error, Class<? extends Throwable> type) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (type.isInstance(cause)) {
                return true;
            }
            if (cause == cause.getCause()) {
                break;
            }
        }
        return false;
    }
}
