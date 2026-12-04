package com.fwms.notification;

import com.fwms.auth.AuthenticatedUser;
import com.fwms.notification.NotificationDtos.NotificationDto;
import com.fwms.notification.NotificationDtos.UnreadCountDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Notifications", description = "The signed in user's in-app messages.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Operation(summary = "The most recent notifications for this user")
    @GetMapping
    public List<NotificationDto> feed(@AuthenticationPrincipal AuthenticatedUser principal) {
        return notificationService.feed(principal.id());
    }

    @Operation(summary = "How many are still unread")
    @GetMapping("/unread-count")
    public UnreadCountDto unreadCount(@AuthenticationPrincipal AuthenticatedUser principal) {
        return new UnreadCountDto(notificationService.unreadCount(principal.id()));
    }

    @Operation(summary = "Mark one notification as read")
    @PatchMapping("/{id}/read")
    public NotificationDto markRead(@AuthenticationPrincipal AuthenticatedUser principal,
                                    @PathVariable Long id) {
        return notificationService.markRead(principal.id(), id);
    }
}
