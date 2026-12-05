package com.commerceadda.notification.web;

import com.commerceadda.notification.domain.NotificationChannel;
import com.commerceadda.notification.domain.NotificationStatus;
import com.commerceadda.notification.service.NotificationService;
import com.commerceadda.notification.web.dto.NotificationDtos.AdminSendNotificationRequest;
import com.commerceadda.notification.web.dto.NotificationDtos.NotificationResponse;
import com.commerceadda.notification.web.dto.NotificationDtos.PageResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/notifications")
public class AdminNotificationController {

    private final NotificationService notificationService;

    public AdminNotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATIONS')")
    public ResponseEntity<PageResponse<NotificationResponse>> listAllNotifications(
            @RequestParam(required = false) UUID userId,
            @RequestParam(required = false) NotificationChannel channel,
            @RequestParam(required = false) NotificationStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(notificationService.listAdminNotifications(userId, channel, status, page, size));
    }

    @PostMapping("/send")
    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATIONS', 'SYSTEM')")
    public ResponseEntity<List<NotificationResponse>> sendManualNotification(
            @Valid @RequestBody AdminSendNotificationRequest request
    ) {
        String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(notificationService.sendAdminNotification(request, correlationId));
    }
}
