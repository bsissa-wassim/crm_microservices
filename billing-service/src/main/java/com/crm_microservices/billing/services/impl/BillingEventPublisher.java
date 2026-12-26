package com.crm_microservices.billing.services.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.stream.function.StreamBridge;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

@Component
@RequiredArgsConstructor
@Slf4j
public class BillingEventPublisher {
    private final StreamBridge streamBridge;
    private final ObjectMapper objectMapper;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    @Value("${crm.events.transport:kafka}")
    private String transport;
    @Value("${dapr.http.port:3500}")
    private int daprPort;

    public void publish(String binding, Object event) {
        if (TransactionSynchronizationManager.isActualTransactionActive()
                && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() { send(binding, event); }
            });
        } else {
            send(binding, event);
        }
    }

    private void send(String binding, Object event) {
        try {
            if ("dapr".equals(transport) && "emailNotification-out-0".equals(binding)) {
                var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + daprPort
                        + "/v1.0/publish/crm-pubsub/crm-email"))
                        .timeout(Duration.ofSeconds(10)).header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(event))).build();
                var response = client.send(request, HttpResponse.BodyHandlers.discarding());
                if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    log.error("Dapr publication rejected: binding={}, status={}", binding, response.statusCode());
                }
            } else if (!streamBridge.send(binding, event)) {
                log.error("Event publication rejected for binding {}", binding);
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.error("Event publication interrupted for binding {}", binding);
        } catch (Exception ex) {
            log.error("Event publication failed for binding {}", binding);
        }
    }
}
