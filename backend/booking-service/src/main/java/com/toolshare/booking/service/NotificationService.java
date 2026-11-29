package com.toolshare.booking.service;

import com.toolshare.booking.dto.NotificationResponse;
import com.toolshare.booking.model.Notification;
import com.toolshare.booking.repository.NotificationRepository;
import com.toolshare.booking.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    /** Maximum number of notifications returned per user to prevent unbounded queries. */
    private static final int MAX_NOTIFICATIONS = 100;

    private final NotificationRepository notificationRepository;

    public NotificationService(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @Transactional
    public Notification createNotification(UUID recipientId, String type, String title, String body, UUID bookingId) {
        if (recipientId == null) return null;

        // Validate required fields — DB columns are NOT NULL
        if (title == null || title.isBlank()) {
            log.warn("Skipping notification: title is null or blank for recipient {}", recipientId);
            return null;
        }
        if (body == null || body.isBlank()) {
            log.warn("Skipping notification: body is null or blank for recipient {}", recipientId);
            return null;
        }

        Notification notification = new Notification();
        notification.setUserId(recipientId);
        notification.setType(type != null ? type : "booking");
        // Truncate to match DB column length limits (title=200, body=1000)
        notification.setTitle(title.length() > 200 ? title.substring(0, 200) : title);
        notification.setBody(body.length() > 1000 ? body.substring(0, 1000) : body);
        notification.setBookingId(bookingId);
        notification.setRead(false);
        return notificationRepository.save(notification);
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> getMyNotifications(CurrentUser currentUser) {
        if (currentUser == null || currentUser.id() == null) return List.of();
        return notificationRepository.findByUserIdOrderByCreatedAtDesc(currentUser.id())
                .stream()
                .limit(MAX_NOTIFICATIONS)
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public long getUnreadCount(CurrentUser currentUser) {
        if (currentUser == null || currentUser.id() == null) return 0;
        return notificationRepository.countByUserIdAndIsReadFalse(currentUser.id());
    }

    @Transactional
    public void markAsRead(UUID notificationId, CurrentUser currentUser) {
        if (notificationId == null || currentUser == null || currentUser.id() == null) return;
        notificationRepository.findNotificationById(notificationId).ifPresent(n -> {
            if (currentUser.isAdmin() || n.getUserId().equals(currentUser.id())) {
                n.setRead(true);
                notificationRepository.save(n);
            }
        });
    }

    @Transactional
    public void markAllAsRead(CurrentUser currentUser) {
        if (currentUser != null && currentUser.id() != null) {
            notificationRepository.markAllAsRead(currentUser.id());
        }
    }

    private NotificationResponse toResponse(Notification n) {
        return new NotificationResponse(
                n.getId(),
                n.getType(),
                n.getTitle(),
                n.getBody(),
                n.getBookingId(),
                n.isRead(),
                n.getCreatedAt()
        );
    }
}
