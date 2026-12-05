package com.returnloop.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class SmsNotificationService implements NotificationService {

    private static final Logger log = LoggerFactory.getLogger(SmsNotificationService.class);

    @Override
    public NotificationChannel channel() {
        return NotificationChannel.SMS;
    }

    @Override
    public void send(NotificationMessage message) {
        try {
            if (message == null) {
                log.info("[SMS] empty notification message");
                return;
            }
            log.info("[SMS] to={} subject={} body={}",
                    message.recipient(), message.subject(), message.body());
        } catch (Exception ex) {
            log.warn("[SMS] failed to log notification: {}", ex.getMessage());
        }
    }
}
