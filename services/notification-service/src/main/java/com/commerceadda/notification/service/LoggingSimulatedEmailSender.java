package com.commerceadda.notification.service;

import com.commerceadda.notification.config.NotificationProperties;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class LoggingSimulatedEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingSimulatedEmailSender.class);

    private final NotificationProperties properties;

    public LoggingSimulatedEmailSender(NotificationProperties properties) {
        this.properties = properties;
    }

    @Override
    public void send(UUID notificationId, String recipientEmail, String subject, String body) {
        if (properties.simulateEmailFailure()) {
            throw new IllegalStateException("Simulated SMTP failure for notificationId=" + notificationId);
        }
        log.info("Simulated EMAIL dispatched from={} to={} notificationId={} subject={}",
                properties.fromAddress(), recipientEmail, notificationId, subject);
    }
}
