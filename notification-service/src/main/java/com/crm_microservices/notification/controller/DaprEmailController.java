package com.crm_microservices.notification.controller;

import com.crm_microservices.common.event.notification.EmailNotificationEvent;
import com.crm_microservices.notification.service.NotificationService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Map;

@RestController
@ConditionalOnProperty(name = "crm.events.transport", havingValue = "dapr")
public class DaprEmailController {
    private final NotificationService notifications;
    private final ObjectMapper mapper;
    private final StringRedisTemplate redis;
    private final byte[] appToken;

    public DaprEmailController(NotificationService notifications, ObjectMapper mapper,
            StringRedisTemplate redis, @Value("${APP_API_TOKEN}") String appToken) {
        if (appToken.isBlank()) { throw new IllegalArgumentException("Dapr app token must not be blank"); }
        this.notifications = notifications;
        this.mapper = mapper;
        this.redis = redis;
        this.appToken = appToken.getBytes(StandardCharsets.UTF_8);
    }

    private void authorize(String token) {
        if (token == null || !MessageDigest.isEqual(appToken, token.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
    }

    @GetMapping("/dapr/subscribe")
    public java.util.List<Object> subscriptions(@RequestHeader(value = "dapr-api-token", required = false) String token) {
        authorize(token);
        return java.util.List.of(); // Subscriptions are declared in Kubernetes.
    }

    @GetMapping("/dapr/config")
    public Map<String, Object> configuration(@RequestHeader(value = "dapr-api-token", required = false) String token) {
        authorize(token);
        return Map.of("entities", java.util.List.of());
    }

    @PostMapping("/internal/events/email")
    public Map<String, String> receive(@RequestHeader(value = "dapr-api-token", required = false) String token,
            @RequestBody JsonNode envelope) throws Exception {
        authorize(token);
        String eventId = envelope.path("id").asText();
        if (eventId.isBlank() || !envelope.has("data")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "CloudEvent id and data required");
        }
        String key = "notification:email:" + eventId;
        if (Boolean.TRUE.equals(redis.hasKey(key + ":done"))) { return Map.of("status", "SUCCESS"); }
        // In-flight duplicates are retried; a crash releases the lease through its TTL.
        if (!Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key + ":lock", "processing", Duration.ofMinutes(2)))) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Event already being processed");
        }
        try {
            notifications.sendEmail(mapper.treeToValue(envelope.get("data"), EmailNotificationEvent.class));
            redis.opsForValue().set(key + ":done", "sent", Duration.ofDays(7));
            return Map.of("status", "SUCCESS");
        } finally {
            redis.delete(key + ":lock");
        }
        // SMTP success followed by a crash before recording completion can still duplicate a delivery.
    }
}
