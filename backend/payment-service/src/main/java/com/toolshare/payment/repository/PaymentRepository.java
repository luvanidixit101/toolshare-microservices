package com.toolshare.payment.repository;

import com.toolshare.payment.model.Payment;
import com.toolshare.payment.model.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    Optional<Payment> findPaymentById(UUID id);

    List<Payment> findByPayerIdOrOwnerIdOrderByCreatedAtDesc(UUID payerId, UUID ownerId);

    boolean existsByBookingIdAndStatusIn(UUID bookingId, Collection<PaymentStatus> statuses);
}
