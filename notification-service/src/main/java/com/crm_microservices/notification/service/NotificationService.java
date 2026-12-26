package com.crm_microservices.notification.service;


import com.crm_microservices.common.event.notification.EmailNotificationEvent;
import com.crm_microservices.common.event.notification.PushNotificationEvent;
import com.crm_microservices.common.event.notification.SmsNotificationEvent;

public interface NotificationService {

    public void sendEmail(EmailNotificationEvent emailNotificationEvent);

    public void sendSms(SmsNotificationEvent smsNotificationEvent);

    public void sendPushNotification(PushNotificationEvent pushNotificationEvent);

}
