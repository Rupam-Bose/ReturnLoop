package com.returnloop.event.listener;

import com.returnloop.event.InspectionCompletedEvent;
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
public class CustomerNotificationListener {

    private static final Logger log = LoggerFactory.getLogger(CustomerNotificationListener.class);

    private final UserRepository userRepository;
    private final NotificationServiceFactory notificationServiceFactory;

    public CustomerNotificationListener(
            UserRepository userRepository,
            NotificationServiceFactory notificationServiceFactory) {
        this.userRepository = userRepository;
        this.notificationServiceFactory = notificationServiceFactory;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onInspectionCompleted(InspectionCompletedEvent event) {
        try {
            User user = userRepository.findById(event.buyerId()).orElse(null);
            if (user == null) {
                log.warn("CustomerNotificationListener: buyer #{} not found for borrow #{}",
                        event.buyerId(), event.borrowId());
                return;
            }
            NotificationChannel channel = user.getNotificationChannel();
            String recipient = (channel == NotificationChannel.SMS && user.getPhone() != null)
                    ? user.getPhone()
                    : user.getEmail();
            String body = "Inspection " + event.condition() + ": " + event.refundAmount()
                    + " BDT of your " + event.depositAmount()
                    + " BDT deposit was returned to your wallet.";
            notificationServiceFactory
                    .getService(channel)
                    .send(new NotificationMessage(user.getId(), recipient, "Container inspection completed", body));
        } catch (Exception ex) {
            log.warn("CustomerNotificationListener failed for borrow #{}: {}", event.borrowId(), ex.getMessage());
        }
    }
}
