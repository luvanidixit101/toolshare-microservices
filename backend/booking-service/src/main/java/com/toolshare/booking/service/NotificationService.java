package com.toolshare.booking.service;

import com.toolshare.booking.dto.NotificationResponse;
import com.toolshare.booking.model.Notification;
import com.toolshare.booking.repository.NotificationRepository;
import com.toolshare.booking.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;

    public NotificationService(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @Transactional
    public Notification createNotification(UUID recipientId, String type, String title, String body, UUID bookingId) {
        if (recipientId == null) return null;
        Notification notification = new Notification();
        notification.setUserId(recipientId);
        notification.setType(type != null ? type : "booking");
        notification.setTitle(title);
        notification.setBody(body);
        notification.setBookingId(bookingId);
        notification.setRead(false);
        return notificationRepository.save(notification);
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> getMyNotifications(CurrentUser currentUser) {
        if (currentUser == null || currentUser.id() == null) return List.of();
        return notificationRepository.findByUserIdOrderByCreatedAtDesc(currentUser.id())
                .stream()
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
        if (currentUser == null || currentUser.id() == null) return;
        notificationRepository.findById(notificationId).ifPresent(n -> {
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
