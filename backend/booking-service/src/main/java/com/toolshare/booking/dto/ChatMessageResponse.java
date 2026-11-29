package com.toolshare.booking.dto;

import java.time.Instant;
import java.util.UUID;

public record ChatMessageResponse(
        UUID id,
        UUID conversationId,
        UUID senderId,
        String text,
        Instant sentAt,
        boolean mine
) {
}
