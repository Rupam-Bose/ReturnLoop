package com.returnloop.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class EmailNotificationService implements NotificationService {

    private static final Logger log = LoggerFactory.getLogger(EmailNotificationService.class);

    @Override
    public NotificationChannel channel() {
        return NotificationChannel.EMAIL;
    }

    @Override
    public void send(NotificationMessage message) {
        try {
            if (message == null) {
                log.info("[EMAIL] empty notification message");
                return;
            }
            log.info("[EMAIL] to={} subject={} body={}",
                    message.recipient(), message.subject(), message.body());
        } catch (Exception ex) {
            log.warn("[EMAIL] failed to log notification: {}", ex.getMessage());
        }
    }
}
