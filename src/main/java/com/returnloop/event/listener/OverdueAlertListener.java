package com.returnloop.event.listener;

import com.returnloop.event.ContainerReturnedEvent;
import com.returnloop.notification.NotificationChannel;
import com.returnloop.notification.NotificationMessage;
import com.returnloop.notification.NotificationServiceFactory;
import com.returnloop.user.UserRepository;
import com.returnloop.user.entity.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class OverdueAlertListener {

    private static final Logger log = LoggerFactory.getLogger(OverdueAlertListener.class);

    private final UserRepository userRepository;
    private final NotificationServiceFactory notificationServiceFactory;

    public OverdueAlertListener(
            UserRepository userRepository,
            NotificationServiceFactory notificationServiceFactory) {
        this.userRepository = userRepository;
        this.notificationServiceFactory = notificationServiceFactory;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onContainerReturned(ContainerReturnedEvent event) {
        try {
            if (event.crossLocation()) {
                log.info("Cross-location return for borrow #{} (issued partner #{}, returned partner #{})",
                        event.borrowId(), event.issuedPartnerId(), event.returnPartnerId());
            }
            if (event.daysLate() <= 0) {
                return;
            }
            User user = userRepository.findById(event.buyerId()).orElse(null);
            if (user == null) {
                log.warn("OverdueAlertListener: buyer #{} not found for borrow #{}", event.buyerId(), event.borrowId());
                return;
            }
            NotificationChannel channel = user.getNotificationChannel();
            String recipient = (channel == NotificationChannel.SMS && user.getPhone() != null)
                    ? user.getPhone()
                    : user.getEmail();
            String body = "Container returned " + event.daysLate()
                    + " day(s) late. A late fee of " + event.latePenalty()
                    + " BDT will be deducted at inspection.";
            notificationServiceFactory
                    .getService(channel)
                    .send(new NotificationMessage(user.getId(), recipient, "Overdue container return", body));
        } catch (Exception ex) {
            log.warn("OverdueAlertListener failed for borrow #{}: {}", event.borrowId(), ex.getMessage());
        }
    }
}
