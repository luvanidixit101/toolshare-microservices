package com.toolshare.payment.service;

import com.toolshare.payment.client.BookingClient;
import com.toolshare.payment.dto.ConfirmPaymentRequest;
import com.toolshare.payment.dto.PaymentRequest;
import com.toolshare.payment.model.Payment;
import com.toolshare.payment.model.PaymentStatus;
import com.toolshare.payment.repository.PaymentRepository;
import com.toolshare.payment.security.CurrentUser;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PaymentServiceTest {

    private final PaymentRepository paymentRepository = mock(PaymentRepository.class);
    private final PaymentService service = new PaymentService(paymentRepository, true);

    @Test
    void productionModeRejectsMockPayments() {
        PaymentService productionService = new PaymentService(paymentRepository, false);
        UUID dummyOwner = UUID.randomUUID();
        assertThatThrownBy(() -> productionService.createMockPayment(
                new PaymentRequest(UUID.randomUUID(), dummyOwner, BigDecimal.TEN, "INR"),
                new CurrentUser(UUID.randomUUID(), "user@example.com", "Test", "User", "USER")))
                .hasMessageContaining("not configured");
    }

    @Test
    @SuppressWarnings("null")
    void createPaymentCreatesPendingPayment() {
        UUID userId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();

        UUID ownerId = UUID.randomUUID();

        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        var response = service.createMockPayment(
                new PaymentRequest(bookingId, ownerId, new BigDecimal("1500.00"), "INR"),
                new CurrentUser(userId, "renter@example.com", "Renter", "User", "USER")
        );

        assertThat(response.amount()).isEqualByComparingTo("1500.00");
        assertThat(response.currency()).isEqualTo("INR");
        assertThat(response.status()).isEqualTo(PaymentStatus.PENDING);
    }

    @Test
    @SuppressWarnings("null")
    void confirmPaymentRequiresOwnerOrPayerAccess() {
        UUID bookingId = UUID.randomUUID();
        UUID payerId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID otherUserId = UUID.randomUUID();
        UUID paymentId = UUID.randomUUID();

        Payment payment = new Payment();
        payment.setId(paymentId);
        payment.setBookingId(bookingId);
        payment.setPayerId(payerId);
        payment.setOwnerId(ownerId);
        payment.setAmount(new BigDecimal("1500.00"));
        payment.setCurrency("INR");
        payment.setStatus(PaymentStatus.PENDING);

        when(paymentRepository.findPaymentById(paymentId)).thenReturn(Optional.of(payment));

        assertThatThrownBy(() -> service.confirmMockPayment(paymentId, new CurrentUser(otherUserId, "other@example.com", "Other", "User", "USER")))
                .hasMessageContaining("access");
    }

    @Test
    void createPaymentRejectsTamperedAmountAgainstBooking() {
        BookingClient bookingClient = mock(BookingClient.class);
        PaymentService strictService = new PaymentService(paymentRepository, bookingClient, false, true, "", "test_secret");

        UUID bookingId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID renterId = UUID.randomUUID();

        when(bookingClient.getBooking(eq(bookingId), any())).thenReturn(
                new BookingClient.BookingSummary(bookingId, ownerId, renterId,
                        new BigDecimal("1000.00"), new BigDecimal("500.00"), new BigDecimal("250.00"), "PENDING")
        );

        assertThatThrownBy(() -> strictService.createMockPayment(
                new PaymentRequest(bookingId, ownerId, new BigDecimal("1.00"), "INR"),
                new CurrentUser(renterId, "renter@example.com", "Renter", "User", "USER"),
                "Bearer token"
        )).hasMessageContaining("does not match booking total");
    }

    @Test
    void confirmPaymentRejectsInvalidRazorpaySignatureWhenOrderExists() {
        PaymentService strictService = new PaymentService(paymentRepository, null, false, true, "rzp_test_key", "rzp_test_secret");
        UUID paymentId = UUID.randomUUID();
        UUID payerId = UUID.randomUUID();

        Payment payment = new Payment();
        payment.setId(paymentId);
        payment.setBookingId(UUID.randomUUID());
        payment.setPayerId(payerId);
        payment.setOwnerId(UUID.randomUUID());
        payment.setAmount(new BigDecimal("1500.00"));
        payment.setCurrency("INR");
        payment.setRazorpayOrderId("order_real_123");
        payment.setStatus(PaymentStatus.PENDING);

        when(paymentRepository.findPaymentById(paymentId)).thenReturn(Optional.of(payment));

        assertThatThrownBy(() -> strictService.confirmPayment(
                paymentId,
                new ConfirmPaymentRequest("pay_123", "pay_123", "order_real_123", "invalid_sig"),
                new CurrentUser(payerId, "payer@example.com", "Payer", "User", "USER")
        )).hasMessageContaining("Invalid Razorpay payment signature");
    }
}
