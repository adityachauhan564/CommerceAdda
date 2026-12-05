package com.commerceadda.notification.web;

import com.commerceadda.notification.security.AuthenticatedUser;
import com.commerceadda.notification.service.NotificationService;
import com.commerceadda.notification.web.dto.NotificationDtos.MarkAllReadResponse;
import com.commerceadda.notification.web.dto.NotificationDtos.NotificationPreferenceResponse;
import com.commerceadda.notification.web.dto.NotificationDtos.NotificationResponse;
import com.commerceadda.notification.web.dto.NotificationDtos.PageResponse;
import com.commerceadda.notification.web.dto.NotificationDtos.UnreadCountResponse;
import com.commerceadda.notification.web.dto.NotificationDtos.UpdatePreferenceRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public ResponseEntity<PageResponse<NotificationResponse>> listMyNotifications(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(notificationService.listMyNotifications(actor.userId(), unreadOnly, page, size));
    }

    @GetMapping("/unread-count")
    public ResponseEntity<UnreadCountResponse> unreadCount(@AuthenticationPrincipal AuthenticatedUser actor) {
        return ResponseEntity.ok(notificationService.getUnreadCount(actor.userId()));
    }

    @PatchMapping("/{notificationId}/read")
    public ResponseEntity<NotificationResponse> markAsRead(
            @PathVariable UUID notificationId,
            @AuthenticationPrincipal AuthenticatedUser actor
    ) {
        return ResponseEntity.ok(notificationService.markAsRead(notificationId, actor));
    }

    @PatchMapping("/read-all")
    public ResponseEntity<MarkAllReadResponse> markAllAsRead(@AuthenticationPrincipal AuthenticatedUser actor) {
        return ResponseEntity.ok(notificationService.markAllAsRead(actor.userId()));
    }

    @GetMapping("/preferences")
    public ResponseEntity<NotificationPreferenceResponse> getPreferences(
            @AuthenticationPrincipal AuthenticatedUser actor
    ) {
        return ResponseEntity.ok(notificationService.getPreferences(actor.userId()));
    }

    @PutMapping("/preferences")
    public ResponseEntity<NotificationPreferenceResponse> updatePreferences(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody UpdatePreferenceRequest request
    ) {
        return ResponseEntity.ok(notificationService.updatePreferences(actor.userId(), request));
    }
}
