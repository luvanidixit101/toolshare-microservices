package com.toolshare.booking.dto;

import java.time.Instant;
import java.util.UUID;

public record ConversationResponse(
        UUID id,
        UUID participantId,
        String participantName,
        String lastMessage,
        Instant lastMessageAt,
        int unreadCount,
        boolean online
) {
}
