package com.toolshare.booking.service;

import com.toolshare.booking.dto.ChatMessageResponse;
import com.toolshare.booking.dto.ConversationResponse;
import com.toolshare.booking.dto.CreateConversationRequest;
import com.toolshare.booking.dto.SendChatMessageRequest;
import com.toolshare.booking.exception.ApiException;
import com.toolshare.booking.model.ChatConversation;
import com.toolshare.booking.model.ChatMessage;
import com.toolshare.booking.repository.ChatConversationRepository;
import com.toolshare.booking.repository.ChatMessageRepository;
import com.toolshare.booking.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);

    private final ChatConversationRepository conversationRepository;
    private final ChatMessageRepository messageRepository;
    private final NotificationService notificationService;

    public ChatService(
            ChatConversationRepository conversationRepository,
            ChatMessageRepository messageRepository,
            NotificationService notificationService
    ) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.notificationService = notificationService;
    }

    @Transactional(readOnly = true)
    public List<ConversationResponse> getConversations(CurrentUser currentUser) {
        UUID userId = requireUserId(currentUser);
        return conversationRepository.findByUserOneIdOrUserTwoIdOrderByLastMessageAtDesc(userId, userId)
                .stream()
                .map(c -> toResponse(c, userId))
                .toList();
    }

    @Transactional
    public ConversationResponse getOrCreateConversation(CreateConversationRequest request, CurrentUser currentUser) {
        UUID userId = requireUserId(currentUser);
        if (request.participantId().equals(userId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot start a conversation with yourself");
        }

        ChatConversation conversation = conversationRepository.findBetween(userId, request.participantId())
                .orElseGet(() -> {
                    ChatConversation c = new ChatConversation();
                    c.setUserOneId(userId);
                    c.setUserOneName(resolveDisplayName(currentUser));
                    c.setUserTwoId(request.participantId());
                    String otherName = request.participantName();
                    c.setUserTwoName(otherName != null && !otherName.isBlank() ? otherName.trim() : "Tool Owner");
                    c.setLastMessage("");
                    c.setLastMessageAt(Instant.now());
                    return conversationRepository.save(c);
                });

        return toResponse(conversation, userId);
    }

    @Transactional
    public List<ChatMessageResponse> getMessages(UUID conversationId, CurrentUser currentUser) {
        UUID userId = requireUserId(currentUser);
        ChatConversation conversation = findConversation(conversationId);
        requireParticipant(conversation, userId);

        // Clear unread count for current user
        if (conversation.getUserOneId().equals(userId) && conversation.getUserOneUnread() > 0) {
            conversation.setUserOneUnread(0);
            conversationRepository.save(conversation);
        } else if (conversation.getUserTwoId().equals(userId) && conversation.getUserTwoUnread() > 0) {
            conversation.setUserTwoUnread(0);
            conversationRepository.save(conversation);
        }

        return messageRepository.findByConversationIdOrderBySentAtAsc(conversationId)
                .stream()
                .map(m -> toMessageResponse(m, userId))
                .toList();
    }

    @Transactional
    public ChatMessageResponse sendMessage(SendChatMessageRequest request, CurrentUser currentUser) {
        UUID userId = requireUserId(currentUser);
        ChatConversation conversation = findConversation(request.conversationId());
        requireParticipant(conversation, userId);

        String text = request.text().trim();
        ChatMessage message = new ChatMessage();
        message.setConversationId(conversation.getId());
        message.setSenderId(userId);
        message.setText(text);
        ChatMessage saved = messageRepository.save(message);

        conversation.setLastMessage(text);
        conversation.setLastMessageAt(saved.getSentAt());

        UUID recipientId;
        if (conversation.getUserOneId().equals(userId)) {
            recipientId = conversation.getUserTwoId();
            conversation.setUserTwoUnread(conversation.getUserTwoUnread() + 1);
        } else {
            recipientId = conversation.getUserOneId();
            conversation.setUserOneUnread(conversation.getUserOneUnread() + 1);
        }
        conversationRepository.save(conversation);

        try {
            String senderName = resolveDisplayName(currentUser);
            notificationService.createNotification(
                    recipientId,
                    "message",
                    "New Message from " + senderName,
                    text.length() > 120 ? text.substring(0, 120) + "..." : text,
                    null
            );
        } catch (Exception ex) {
            log.warn("Failed to create chat notification: {}", ex.getMessage());
        }

        return toMessageResponse(saved, userId);
    }

    private UUID requireUserId(CurrentUser currentUser) {
        if (currentUser == null || currentUser.id() == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return currentUser.id();
    }

    private ChatConversation findConversation(UUID id) {
        return conversationRepository.findConversationById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Conversation not found"));
    }

    private void requireParticipant(ChatConversation conversation, UUID userId) {
        if (!conversation.getUserOneId().equals(userId) && !conversation.getUserTwoId().equals(userId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You do not have access to this conversation");
        }
    }

    private String resolveDisplayName(CurrentUser currentUser) {
        String name = currentUser.displayName();
        if (name != null && !name.isBlank()) return name;
        return currentUser.email() != null && !currentUser.email().isBlank() ? currentUser.email() : "User";
    }

    private ConversationResponse toResponse(ChatConversation c, UUID currentUserId) {
        boolean isOne = c.getUserOneId().equals(currentUserId);
        return new ConversationResponse(
                c.getId(),
                isOne ? c.getUserTwoId() : c.getUserOneId(),
                isOne ? c.getUserTwoName() : c.getUserOneName(),
                c.getLastMessage() == null ? "" : c.getLastMessage(),
                c.getLastMessageAt(),
                isOne ? c.getUserOneUnread() : c.getUserTwoUnread(),
                false
        );
    }

    private ChatMessageResponse toMessageResponse(ChatMessage m, UUID currentUserId) {
        return new ChatMessageResponse(
                m.getId(),
                m.getConversationId(),
                m.getSenderId(),
                m.getText(),
                m.getSentAt(),
                m.getSenderId().equals(currentUserId)
        );
    }
}
