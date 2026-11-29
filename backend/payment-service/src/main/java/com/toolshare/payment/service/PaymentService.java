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
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Base64;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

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
    private final String razorpayKeyId;
    private final String razorpayKeySecret;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public PaymentService(PaymentRepository paymentRepository, boolean mockPaymentsEnabled) {
        this(paymentRepository, null, mockPaymentsEnabled, false, "", "");
    }

    @Autowired
    public PaymentService(
            PaymentRepository paymentRepository,
            BookingClient bookingClient,
            @Value("${toolshare.payments.mock-enabled:false}") boolean mockPaymentsEnabled,
            @Value("${toolshare.payments.razorpay-enabled:true}") boolean razorpayEnabled,
            @Value("${toolshare.payments.razorpay-key-id:}") String razorpayKeyId,
            @Value("${toolshare.payments.razorpay-key-secret:}") String razorpayKeySecret
    ) {
        this.paymentRepository = paymentRepository;
        this.bookingClient = bookingClient;
        this.mockPaymentsEnabled = mockPaymentsEnabled;
        this.razorpayEnabled = razorpayEnabled;
        this.razorpayKeyId = razorpayKeyId == null ? "" : razorpayKeyId.trim();
        this.razorpayKeySecret = razorpayKeySecret == null ? "" : razorpayKeySecret.trim();
    }

    @Transactional
    public PaymentResponse createMockPayment(PaymentRequest request, CurrentUser currentUser) {
        return createMockPayment(request, currentUser, null);
    }

    @Transactional
    public PaymentResponse createMockPayment(PaymentRequest request, CurrentUser currentUser, String bearerToken) {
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

        BigDecimal authoritativeAmount = request.amount();
        UUID authoritativeOwnerId = request.ownerId();

        // Server-side verification against booking-service
        if (bookingClient != null) {
            BookingClient.BookingSummary booking = bookingClient.getBooking(request.bookingId(), bearerToken);
            if (!currentUser.isAdmin() && !booking.renterId().equals(currentUser.id())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "You can only pay for your own booking");
            }
            if (!"PENDING".equals(booking.status()) && !"APPROVED".equals(booking.status())) {
                throw new ApiException(HttpStatus.CONFLICT, "Booking is not payable in status " + booking.status());
            }
            BigDecimal expected = booking.expectedTotal();
            if (request.amount().compareTo(expected) != 0) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "Payment amount (" + request.amount() + ") does not match booking total (" + expected + ")");
            }
            authoritativeAmount = expected;
            authoritativeOwnerId = booking.ownerId();
        }

        if (paymentRepository.existsByBookingIdAndStatusIn(request.bookingId(), ACTIVE_PAYMENT_STATUSES)) {
            throw new ApiException(HttpStatus.CONFLICT, "An active or completed payment already exists for this booking");
        }

        String razorpayOrderId = null;
        if (razorpayEnabled && !razorpayKeyId.isBlank() && !razorpayKeySecret.isBlank()) {
            razorpayOrderId = createRazorpayOrder(authoritativeAmount, currency, request.bookingId());
        }

        Payment payment = new Payment();
        payment.setBookingId(request.bookingId());
        payment.setPayerId(currentUser.id());
        payment.setOwnerId(authoritativeOwnerId);
        payment.setAmount(authoritativeAmount);
        payment.setCurrency(currency);
        payment.setRazorpayOrderId(razorpayOrderId);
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
        Payment payment = paymentRepository.findPaymentById(paymentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Payment not found"));

        requirePaymentAccess(payment, currentUser);

        return toResponse(payment);
    }

    @Transactional
    @SuppressWarnings("null")
    public PaymentResponse confirmPayment(UUID paymentId, ConfirmPaymentRequest request, CurrentUser currentUser, String bearerToken) {
        requirePaymentsEnabled();
        requireAuthenticated(currentUser);

        Payment payment = paymentRepository.findPaymentById(paymentId)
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

        // Verify Razorpay HMAC-SHA256 signature strictly when a Razorpay order exists or signature is provided
        if (payment.getRazorpayOrderId() != null && !payment.getRazorpayOrderId().isBlank()) {
            if (request == null || request.razorpaySignature() == null || request.razorpaySignature().isBlank()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Razorpay payment signature is required");
            }
            if (request.razorpayOrderId() != null && !request.razorpayOrderId().equals(payment.getRazorpayOrderId())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Razorpay order ID mismatch");
            }
            String rzpPaymentId = request.razorpayPaymentId() != null ? request.razorpayPaymentId() : transactionRef;
            verifyRazorpaySignature(payment.getRazorpayOrderId(), rzpPaymentId, request.razorpaySignature());
        } else if (request != null && request.razorpaySignature() != null && !request.razorpaySignature().isBlank()) {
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

        Payment payment = paymentRepository.findPaymentById(paymentId)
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

        Payment payment = paymentRepository.findPaymentById(paymentId)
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

    private String createRazorpayOrder(BigDecimal amount, String currency, UUID bookingId) {
        try {
            long amountInSubunits = amount.multiply(BigDecimal.valueOf(100)).longValueExact();
            String body = objectMapper.writeValueAsString(Map.of(
                    "amount", amountInSubunits,
                    "currency", currency,
                    "receipt", "bk_" + bookingId.toString().replace("-", "").substring(0, 20)
            ));
            String basicAuth = Base64.getEncoder().encodeToString(
                    (razorpayKeyId + ":" + razorpayKeySecret).getBytes(StandardCharsets.UTF_8)
            );
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.razorpay.com/v1/orders"))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Basic " + basicAuth)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<String> response = client.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.error("Razorpay order creation failed ({}): {}", response.statusCode(), response.body());
                throw new ApiException(HttpStatus.BAD_GATEWAY, "Could not initialize Razorpay payment order");
            }
            JsonNode json = objectMapper.readTree(response.body());
            String orderId = json.path("id").asText("");
            if (orderId.isBlank()) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "Razorpay returned an empty order ID");
            }
            return orderId;
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Razorpay order API error: {}", ex.getMessage());
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Razorpay gateway is unreachable");
        }
    }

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
                payment.getRazorpayOrderId(),
                payment.getCreatedAt(),
                payment.getUpdatedAt()
        );
    }
}
