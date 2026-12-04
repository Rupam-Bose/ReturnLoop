package com.returnloop.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class InAppNotificationService implements NotificationService {

    private static final Logger log = LoggerFactory.getLogger(InAppNotificationService.class);

    @Override
    public NotificationChannel channel() {
        return NotificationChannel.IN_APP;
    }

    @Override
    public void send(NotificationMessage message) {
        try {
            if (message == null) {
                log.info("[IN_APP] empty notification message");
                return;
            }
            log.info("[IN_APP] to={} subject={} body={}",
                    message.recipient(), message.subject(), message.body());
        } catch (Exception ex) {
            log.warn("[IN_APP] failed to log notification: {}", ex.getMessage());
        }
    }
}
