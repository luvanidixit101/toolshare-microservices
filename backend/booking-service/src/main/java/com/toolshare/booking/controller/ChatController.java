package com.toolshare.booking.controller;

import com.toolshare.booking.dto.ApiResponse;
import com.toolshare.booking.dto.ChatMessageResponse;
import com.toolshare.booking.dto.ConversationResponse;
import com.toolshare.booking.dto.CreateConversationRequest;
import com.toolshare.booking.dto.SendChatMessageRequest;
import com.toolshare.booking.security.CurrentUser;
import com.toolshare.booking.service.ChatService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Chat")
@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @Operation(summary = "List user's conversations")
    @GetMapping("/conversations")
    public ApiResponse<List<ConversationResponse>> getConversations(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.ok("Conversations loaded", chatService.getConversations(CurrentUser.from(jwt)));
    }

    @Operation(summary = "Get or create conversation with a participant")
    @PostMapping("/conversations")
    public ApiResponse<ConversationResponse> createConversation(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateConversationRequest request
    ) {
        return ApiResponse.ok("Conversation ready", chatService.getOrCreateConversation(request, CurrentUser.from(jwt)));
    }

    @Operation(summary = "Get messages in a conversation")
    @GetMapping("/conversations/{id}/messages")
    public ApiResponse<List<ChatMessageResponse>> getMessages(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return ApiResponse.ok("Messages loaded", chatService.getMessages(id, CurrentUser.from(jwt)));
    }

    @Operation(summary = "Send a chat message")
    @PostMapping("/messages")
    public ApiResponse<ChatMessageResponse> sendMessage(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody SendChatMessageRequest request
    ) {
        return ApiResponse.ok("Message sent", chatService.sendMessage(request, CurrentUser.from(jwt)));
    }
}
