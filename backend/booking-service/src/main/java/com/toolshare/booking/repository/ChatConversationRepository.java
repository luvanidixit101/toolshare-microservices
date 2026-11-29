package com.toolshare.booking.repository;

import com.toolshare.booking.model.ChatConversation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChatConversationRepository extends JpaRepository<ChatConversation, UUID> {

    List<ChatConversation> findByUserOneIdOrUserTwoIdOrderByLastMessageAtDesc(UUID userOneId, UUID userTwoId);

    @Query("SELECT c FROM ChatConversation c WHERE " +
            "(c.userOneId = :a AND c.userTwoId = :b) OR (c.userOneId = :b AND c.userTwoId = :a)")
    Optional<ChatConversation> findBetween(@Param("a") UUID a, @Param("b") UUID b);

    Optional<ChatConversation> findConversationById(UUID id);
}
