package org.railway.tickets.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.railway.tickets.service.NotificationService;

@Slf4j
public class EmailNotificationService implements NotificationService {
    @Override
    public void sendNotification(String recipient, String message) {
        log.info("[EMAIL -> {}] {}", recipient, message);
    }
}
