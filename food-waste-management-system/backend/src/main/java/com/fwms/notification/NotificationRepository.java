package com.fwms.notification;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    List<Notification> findByRecipientUserIdOrderByCreatedAtDescIdDesc(Long userId, Pageable pageable);

    long countByRecipientUserIdAndReadAtIsNull(Long userId);

    Optional<Notification> findByIdAndRecipientUserId(Long id, Long userId);
}
