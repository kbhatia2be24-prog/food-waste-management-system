package com.fwms.notification;

import com.fwms.common.NotFoundException;
import com.fwms.donation.Ngo;
import com.fwms.notification.NotificationDtos.NotificationDto;
import com.fwms.user.User;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes and reads in-app notifications. Messages are stored rather than only emailed, so the
 * system is useful with SMTP switched off, which is how it runs in development.
 */
@Service
@Transactional(readOnly = true)
public class NotificationService {

    private static final int FEED_SIZE = 50;

    private final NotificationRepository notifications;

    public NotificationService(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    public List<NotificationDto> feed(Long userId) {
        return notifications
                .findByRecipientUserIdOrderByCreatedAtDescIdDesc(userId, PageRequest.of(0, FEED_SIZE))
                .stream()
                .map(NotificationService::toDto)
                .toList();
    }

    public long unreadCount(Long userId) {
        return notifications.countByRecipientUserIdAndReadAtIsNull(userId);
    }

    @Transactional
    public NotificationDto markRead(Long userId, Long notificationId) {
        Notification row = notifications.findByIdAndRecipientUserId(notificationId, userId)
                .orElseThrow(() -> new NotFoundException("That notification does not exist."));
        if (row.getReadAt() == null) {
            row.setReadAt(LocalDateTime.now());
            notifications.save(row);
        }
        return toDto(row);
    }

    @Transactional
    public void notifyUser(User recipient, String title, String body, String relatedType, Long relatedId) {
        Notification row = new Notification();
        row.setRecipientUser(recipient);
        row.setChannel(NotificationChannel.IN_APP);
        row.setTitle(title);
        row.setBody(body);
        row.setRelatedType(relatedType);
        row.setRelatedId(relatedId);
        notifications.save(row);
    }

    @Transactional
    public void notifyNgo(Ngo recipient, String title, String body, String relatedType, Long relatedId) {
        Notification row = new Notification();
        row.setRecipientNgo(recipient);
        row.setChannel(NotificationChannel.IN_APP);
        row.setTitle(title);
        row.setBody(body);
        row.setRelatedType(relatedType);
        row.setRelatedId(relatedId);
        notifications.save(row);
    }

    private static NotificationDto toDto(Notification row) {
        // The client shows one line, so the title and body are joined into the message it reads.
        String message = row.getTitle() == null || row.getTitle().isBlank()
                ? row.getBody()
                : row.getTitle() + " - " + row.getBody();
        return new NotificationDto(
                row.getId(),
                message,
                row.getReadAt() != null,
                row.getCreatedAt() == null ? null
                        : row.getCreatedAt().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
    }
}
