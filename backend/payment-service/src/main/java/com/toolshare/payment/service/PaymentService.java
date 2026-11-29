package com.toolshare.payment.service;

import com.toolshare.payment.client.BookingClient;
import com.toolshare.payment.dto.ConfirmPaymentRequest;
import com.toolshare.payment.dto.PaymentRequest;
import com.toolshare.payment.dto.PaymentResponse;
import com.toolshare.payment.exception.ApiException;
import com.toolshare.payment.model.Payment;
import com.toolshare.payment.model.PaymentStatus;
import com.toolshare.payment.repository.PaymentRepository;
import com.toolshare.payment.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    /** Allowed currency codes for validation. */
    private static final Set<String> ALLOWED_CURRENCIES = Set.of("INR", "USD", "EUR", "GBP");
    private static final EnumSet<PaymentStatus> ACTIVE_PAYMENT_STATUSES =
            EnumSet.of(PaymentStatus.PENDING, PaymentStatus.SUCCESS, PaymentStatus.TEST_SUCCESS);

    private final PaymentRepository paymentRepository;
    private final BookingClient bookingClient;
    private final boolean mockPaymentsEnabled;
    private final boolean razorpayEnabled;
    private final String razorpayKeySecret;

    public PaymentService(PaymentRepository paymentRepository, boolean mockPaymentsEnabled) {
        this(paymentRepository, null, mockPaymentsEnabled, false, "");
    }

    @Autowired
    public PaymentService(
            PaymentRepository paymentRepository,
            BookingClient bookingClient,
            @Value("${toolshare.payments.mock-enabled:false}") boolean mockPaymentsEnabled,
            @Value("${toolshare.payments.razorpay-enabled:true}") boolean razorpayEnabled,
            @Value("${toolshare.payments.razorpay-key-secret:}") String razorpayKeySecret
    ) {
        this.paymentRepository = paymentRepository;
        this.bookingClient = bookingClient;
        this.mockPaymentsEnabled = mockPaymentsEnabled;
        this.razorpayEnabled = razorpayEnabled;
        this.razorpayKeySecret = razorpayKeySecret == null ? "" : razorpayKeySecret.trim();
    }

    @Transactional
    public PaymentResponse createMockPayment(PaymentRequest request, CurrentUser currentUser) {
        requirePaymentsEnabled();
        requireAuthenticated(currentUser);

        if (request.amount().compareTo(new BigDecimal("99999999.99")) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Payment amount exceeds supported limit");
        }

        // Validate currency format
        String currency = request.currency().toUpperCase().trim();
        if (!ALLOWED_CURRENCIES.contains(currency)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Unsupported currency: " + currency + ". Allowed: " + ALLOWED_CURRENCIES);
        }

        if (paymentRepository.existsByBookingIdAndStatusIn(request.bookingId(), ACTIVE_PAYMENT_STATUSES)) {
            throw new ApiException(HttpStatus.CONFLICT, "An active or completed payment already exists for this booking");
        }

        Payment payment = new Payment();
        payment.setBookingId(request.bookingId());
        payment.setPayerId(currentUser.id());
        payment.setOwnerId(request.ownerId());
        payment.setAmount(request.amount());
        payment.setCurrency(currency);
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
        requireAuthenticated(currentUser);
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Payment not found"));

        requirePaymentAccess(payment, currentUser);

        return toResponse(payment);
    }

    @Transactional
    @SuppressWarnings("null")
    public PaymentResponse confirmPayment(UUID paymentId, ConfirmPaymentRequest request, CurrentUser currentUser, String bearerToken) {
        requirePaymentsEnabled();
        requireAuthenticated(currentUser);

        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Payment not found"));

        // Only payer or admin can confirm a payment
        requirePayerOrAdmin(payment, currentUser);

        if (payment.getStatus() == PaymentStatus.SUCCESS || payment.getStatus() == PaymentStatus.TEST_SUCCESS) {
            log.info("Payment {} already confirmed (status={}), returning existing record", paymentId, payment.getStatus());
            return toResponse(payment);
        }

        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Payment cannot be confirmed from status " + payment.getStatus());
        }

        String transactionRef = request != null ? request.resolveTransactionRef() : null;
        if (transactionRef == null || transactionRef.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Payment transaction reference is required");
        }

        // Verify Razorpay HMAC-SHA256 signature whenever signature/orderId are provided or secret is enforced
        if (request != null && request.razorpaySignature() != null && !request.razorpaySignature().isBlank()) {
            verifyRazorpaySignature(request.razorpayOrderId(), request.razorpayPaymentId(), request.razorpaySignature());
        } else if (razorpayEnabled && !razorpayKeySecret.isBlank() && !transactionRef.startsWith("pay_")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid Razorpay payment reference or missing signature");
        }

        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setTransactionRef(transactionRef);
        Payment saved = paymentRepository.save(payment);
        if (bookingClient != null) {
            bookingClient.notifyPaymentConfirmed(saved.getBookingId(), bearerToken);
        }
        log.info("Payment {} confirmed with ref {}", paymentId, saved.getTransactionRef());
        return toResponse(saved);
    }

    @Transactional
    @SuppressWarnings("null")
    public PaymentResponse confirmPayment(UUID paymentId, ConfirmPaymentRequest request, CurrentUser currentUser) {
        return confirmPayment(paymentId, request, currentUser, null);
    }

    @Transactional
    @SuppressWarnings("null")
    public PaymentResponse confirmPayment(UUID paymentId, String transactionRef, CurrentUser currentUser) {
        return confirmPayment(paymentId, new ConfirmPaymentRequest(transactionRef, null, null, null), currentUser, null);
    }

    @Transactional
    @SuppressWarnings("null")
    public PaymentResponse confirmMockPayment(UUID paymentId, CurrentUser currentUser) {
        return confirmMockPayment(paymentId, currentUser, null);
    }

    @Transactional
    @SuppressWarnings("null")
    public PaymentResponse confirmMockPayment(UUID paymentId, CurrentUser currentUser, String bearerToken) {
        if (!mockPaymentsEnabled) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Mock payment endpoints are disabled");
        }
        requireAuthenticated(currentUser);

        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Payment not found"));

        requirePayerOrAdmin(payment, currentUser);

        if (payment.getStatus() == PaymentStatus.SUCCESS || payment.getStatus() == PaymentStatus.TEST_SUCCESS) {
            return toResponse(payment);
        }
        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Payment cannot be confirmed from status " + payment.getStatus());
        }

        payment.setStatus(PaymentStatus.TEST_SUCCESS);
        payment.setTransactionRef("MOCK_TXN_" + System.currentTimeMillis());
        Payment saved = paymentRepository.save(payment);
        if (bookingClient != null) {
            bookingClient.notifyPaymentConfirmed(saved.getBookingId(), bearerToken);
        }
        return toResponse(saved);
    }

    @Transactional
    @SuppressWarnings("null")
    public PaymentResponse failMockPayment(UUID paymentId, CurrentUser currentUser) {
        if (!mockPaymentsEnabled) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Mock payment endpoints are disabled");
        }
        requireAuthenticated(currentUser);

        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Payment not found"));

        requirePayerOrAdmin(payment, currentUser);

        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Only pending payments can be marked failed (current status: " + payment.getStatus() + ")");
        }

        payment.setStatus(PaymentStatus.FAILED);
        return toResponse(paymentRepository.save(payment));
    }

    // ========== Helper methods ==========

    private void verifyRazorpaySignature(String orderId, String paymentId, String signature) {
        if (razorpayKeySecret.isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Razorpay secret is not configured");
        }
        if (orderId == null || orderId.isBlank() || paymentId == null || paymentId.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Razorpay orderId and paymentId are required for signature verification");
        }
        try {
            String payload = orderId + "|" + paymentId;
            Mac sha256Hmac = Mac.getInstance("HmacSHA256");
            sha256Hmac.init(new SecretKeySpec(razorpayKeySecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String expected = HexFormat.of().formatHex(sha256Hmac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
            boolean valid = MessageDigest.isEqual(
                    expected.getBytes(StandardCharsets.UTF_8),
                    signature.toLowerCase().getBytes(StandardCharsets.UTF_8)
            );
            if (!valid) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid Razorpay payment signature");
            }
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to verify Razorpay signature");
        }
    }

    private void requirePaymentsEnabled() {
        if (!mockPaymentsEnabled && !razorpayEnabled) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Online payments are not configured. No payment has been collected.");
        }
    }

    /** Ensure the current user is authenticated with a valid ID. */
    private void requireAuthenticated(CurrentUser currentUser) {
        if (currentUser == null || currentUser.id() == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Authentication required for payment operations.");
        }
    }

    /** Ensure the current user is the payer, owner, or an admin. */
    private void requirePaymentAccess(Payment payment, CurrentUser currentUser) {
        requireAuthenticated(currentUser);
        if (!currentUser.isAdmin()
                && !payment.getPayerId().equals(currentUser.id())
                && !payment.getOwnerId().equals(currentUser.id())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You do not have access to this payment");
        }
    }

    /** Ensure only the payer or an admin can confirm or fail a payment. */
    private void requirePayerOrAdmin(Payment payment, CurrentUser currentUser) {
        requireAuthenticated(currentUser);
        if (!currentUser.isAdmin() && !payment.getPayerId().equals(currentUser.id())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You do not have access to modify this payment");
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
