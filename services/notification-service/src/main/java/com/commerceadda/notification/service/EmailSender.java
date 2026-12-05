package com.commerceadda.notification.service;

import java.util.UUID;

/**
 * Pluggable email delivery adapter isolated from order/payment transactions.
 */
public interface EmailSender {

    void send(UUID notificationId, String recipientEmail, String subject, String body);
}
