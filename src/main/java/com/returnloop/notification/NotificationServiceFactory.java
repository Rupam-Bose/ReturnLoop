package com.returnloop.notification;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class NotificationServiceFactory {

    private final Map<NotificationChannel, NotificationService> services =
            new EnumMap<>(NotificationChannel.class);

    public NotificationServiceFactory(List<NotificationService> implementations) {
        if (implementations != null) {
            for (NotificationService service : implementations) {
                services.put(service.channel(), service);
            }
        }
    }

    public NotificationService getService(NotificationChannel channel) {
        NotificationChannel effective = (channel == null) ? NotificationChannel.EMAIL : channel;
        NotificationService service = services.get(effective);
        if (service == null) {
            throw new IllegalStateException("No NotificationService registered for channel: " + effective);
        }
        return service;
    }
}
