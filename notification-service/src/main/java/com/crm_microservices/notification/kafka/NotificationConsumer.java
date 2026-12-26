package com.crm_microservices.notification.kafka;

import com.crm_microservices.notification.service.NotificationService;
import com.crm_microservices.common.event.notification.EmailNotificationEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import java.util.function.Consumer;

@Configuration
@ConditionalOnProperty(name = "crm.events.transport", havingValue = "kafka", matchIfMissing = true)
@RequiredArgsConstructor
public class NotificationConsumer {
    private final NotificationService notificationService;

    @Bean
    public Consumer<EmailNotificationEvent> emailNotificationFunction() {
        return notificationService::sendEmail;
    }
}
