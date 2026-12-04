package com.fwms.notification;

/** How a notification reached its recipient. Email is only attempted when SMTP is configured. */
public enum NotificationChannel {
    IN_APP,
    EMAIL
}
