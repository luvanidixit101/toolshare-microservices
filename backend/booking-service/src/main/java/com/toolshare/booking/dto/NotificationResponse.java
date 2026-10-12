package com.toolshare.booking.dto;

import java.time.Instant;
import java.util.UUID;

public record NotificationResponse(
        UUID id,
        String type,
        String title,
        String body,
        UUID bookingId,
        boolean read,
        Instant createdAt
) {
}
