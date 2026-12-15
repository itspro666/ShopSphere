package com.shopsphere.payment.api;

import com.shopsphere.payment.service.NotificationOutboxAdminService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/notifications/outbox")
@PreAuthorize("hasRole('ADMIN')")
public class AdminNotificationOutboxController {
    private final NotificationOutboxAdminService notifications;

    public AdminNotificationOutboxController(NotificationOutboxAdminService notifications) {
        this.notifications = notifications;
    }

    @GetMapping("/dead")
    public List<NotificationOutboxAdminService.DeadNotification> deadLetters() {
        return notifications.deadLetters();
    }

    @PostMapping("/{id}/replay")
    public void replay(@PathVariable String id) {
        notifications.replay(id);
    }
}
