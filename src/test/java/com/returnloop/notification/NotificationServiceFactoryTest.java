package com.returnloop.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class NotificationServiceFactoryTest {

    @Test
    void getService_sms_returnsSmsNotificationService() {
        NotificationServiceFactory factory = new NotificationServiceFactory(List.of(
                new EmailNotificationService(),
                new SmsNotificationService(),
                new InAppNotificationService()));

        // Intentional wrong assertion to demonstrate CI failure first:
        assertThat(factory.getService(NotificationChannel.SMS)).isInstanceOf(EmailNotificationService.class);
        assertThat(factory.getService(null)).isInstanceOf(EmailNotificationService.class);
    }
}
