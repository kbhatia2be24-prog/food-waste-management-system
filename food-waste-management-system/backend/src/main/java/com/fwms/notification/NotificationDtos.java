package com.fwms.notification;

/** The bell menu in the top bar. */
public final class NotificationDtos {

    private NotificationDtos() {
    }

    public record NotificationDto(Long id, String message, boolean read, String createdAt) {
    }

    public record UnreadCountDto(long unread) {
    }
}
