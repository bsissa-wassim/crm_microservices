package com.crm_microservices.gateway.filter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.Collections;
import java.util.Set;

@Component
public class LoggingFilter implements GlobalFilter, Ordered {

    private static final Logger LOGGER = LoggerFactory.getLogger(LoggingFilter.class);

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();

        // Log route information if available
        Set<String> routeIds = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR) != null
                ? Collections
                        .singleton(((Route) exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR)).getId())
                : Collections.emptySet();

        // Do not log headers or query parameters, which may contain credentials or personal data.
        LOGGER.info("Request: {} {} (Route: {})",
                request.getMethod(),
                request.getPath().value(),
                String.join(", ", routeIds));

        return chain.filter(exchange)
                .then(Mono.fromRunnable(() -> {
                    // Log response with more details
                    LOGGER.info("Response: {} (Route: {})",
                            exchange.getResponse().getStatusCode(),
                            String.join(", ", routeIds));
                }));
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
