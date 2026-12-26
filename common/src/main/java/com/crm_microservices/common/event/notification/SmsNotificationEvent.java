package com.crm_microservices.common.event.notification;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
public class SmsNotificationEvent {
    private String phoneNumber;
    private String message;
}
