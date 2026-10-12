package com.toolshare.payment.service;

import com.toolshare.payment.dto.PaymentRequest;
import com.toolshare.payment.dto.PaymentResponse;
import com.toolshare.payment.exception.ApiException;
import com.toolshare.payment.model.Payment;
import com.toolshare.payment.model.PaymentStatus;
import com.toolshare.payment.repository.PaymentRepository;
import com.toolshare.payment.security.CurrentUser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final boolean mockPaymentsEnabled;
    private final boolean razorpayEnabled;

    public PaymentService(PaymentRepository paymentRepository, boolean mockPaymentsEnabled) {
        this(paymentRepository, mockPaymentsEnabled, true);
    }

    @Autowired
    public PaymentService(
            PaymentRepository paymentRepository,
            @Value("${toolshare.payments.mock-enabled:true}") boolean mockPaymentsEnabled,
            @Value("${toolshare.payments.razorpay-enabled:true}") boolean razorpayEnabled
    ) {
        this.paymentRepository = paymentRepository;
        this.mockPaymentsEnabled = mockPaymentsEnabled;
        this.razorpayEnabled = razorpayEnabled;
    }

    @Transactional
    public PaymentResponse createMockPayment(PaymentRequest request, CurrentUser currentUser) {
        requirePaymentsEnabled();
        Payment payment = new Payment();
        payment.setBookingId(request.bookingId());
        payment.setPayerId(currentUser != null && currentUser.id() != null ? currentUser.id() : UUID.randomUUID());
        payment.setOwnerId(UUID.randomUUID());
        payment.setAmount(request.amount());
        payment.setCurrency(request.currency().toUpperCase());
        payment.setStatus(PaymentStatus.PENDING);

        return toResponse(paymentRepository.save(payment));
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> myPayments(CurrentUser currentUser) {
        if (currentUser == null || currentUser.id() == null) return List.of();
        return paymentRepository.findByPayerIdOrOwnerIdOrderByCreatedAtDesc(currentUser.id(), currentUser.id())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    @SuppressWarnings("null")
    public PaymentResponse getPayment(UUID paymentId, CurrentUser currentUser) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Payment not found"));

        if (currentUser != null && currentUser.id() != null && !currentUser.isAdmin()) {
            if (!payment.getPayerId().equals(currentUser.id()) && !payment.getOwnerId().equals(currentUser.id())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "You do not have access to this payment");
            }
        }

        return toResponse(payment);
    }

    @Transactional
    @SuppressWarnings("null")
    public PaymentResponse confirmPayment(UUID paymentId, String transactionRef, CurrentUser currentUser) {
        requirePaymentsEnabled();
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Payment not found"));

        if (payment.getStatus() == PaymentStatus.SUCCESS || payment.getStatus() == PaymentStatus.TEST_SUCCESS) {
            return toResponse(payment);
        }

        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setTransactionRef(transactionRef != null && !transactionRef.isBlank() ? transactionRef : "RZP_" + System.currentTimeMillis());
        return toResponse(paymentRepository.save(payment));
    }

    @Transactional
    @SuppressWarnings("null")
    public PaymentResponse confirmMockPayment(UUID paymentId, CurrentUser currentUser) {
        return confirmPayment(paymentId, "MOCK_TXN_" + System.currentTimeMillis(), currentUser);
    }

    @Transactional
    @SuppressWarnings("null")
    public PaymentResponse failMockPayment(UUID paymentId, CurrentUser currentUser) {
        requirePaymentsEnabled();
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Payment not found"));

        if (!payment.getPayerId().equals(currentUser.id()) && !payment.getOwnerId().equals(currentUser.id()) && !currentUser.isAdmin()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You do not have access to this payment");
        }

        payment.setStatus(PaymentStatus.FAILED);
        return toResponse(paymentRepository.save(payment));
    }

    private void requirePaymentsEnabled() {
        if (!mockPaymentsEnabled && !razorpayEnabled) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Online payments are not configured. No payment has been collected.");
        }
    }

    private PaymentResponse toResponse(Payment payment) {
        return new PaymentResponse(
                payment.getId(),
                payment.getBookingId(),
                payment.getPayerId(),
                payment.getOwnerId(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getStatus(),
                payment.getTransactionRef(),
                payment.getCreatedAt(),
                payment.getUpdatedAt()
        );
    }
}
