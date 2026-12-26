package com.crm_microservices.notification.service;

import com.crm_microservices.common.event.notification.EmailNotificationEvent;
import com.crm_microservices.common.event.notification.PushNotificationEvent;
import com.crm_microservices.common.event.notification.SmsNotificationEvent;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import java.nio.charset.StandardCharsets;

@Service
public class NotificationServiceImpl implements NotificationService {
    private final JavaMailSender javaMailSender;
    private final String sender;

    public NotificationServiceImpl(JavaMailSender javaMailSender,
            @Value("${notification.mail.from:noreply@crm.local}") String sender) {
        this.javaMailSender = javaMailSender;
        this.sender = sender;
    }

    @Override
    public void sendEmail(EmailNotificationEvent event) {
        if (event == null || !StringUtils.hasText(event.getEmail())
                || !StringUtils.hasText(event.getSubject()) || !StringUtils.hasText(event.getMessage())) {
            throw new IllegalArgumentException("Email destination, subject and message are required");
        }
        try {
            InternetAddress recipient = new InternetAddress(event.getEmail(), true);
            recipient.validate();
            var message = javaMailSender.createMimeMessage();
            var helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
            helper.setFrom(sender);
            helper.setTo(recipient);
            helper.setSubject(event.getSubject());
            helper.setText(event.getMessage(), false);
            javaMailSender.send(message);
        } catch (MessagingException ex) {
            throw new MailPreparationException("Unable to prepare email notification", ex);
        }
        // Delivery exceptions propagate to the binder for retry/DLQ handling.
    }

    @Override
    public void sendSms(SmsNotificationEvent event) {
        throw new UnsupportedOperationException("SMS provider is not configured");
    }

    @Override
    public void sendPushNotification(PushNotificationEvent event) {
        throw new UnsupportedOperationException("Push provider is not configured");
    }
}
