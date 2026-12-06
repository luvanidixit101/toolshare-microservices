package com.toolshare.booking.service;

import com.toolshare.booking.client.ToolClient;
import com.toolshare.booking.client.UserClient;
import com.toolshare.booking.dto.BookingResponse;
import com.toolshare.booking.dto.CreateBookingRequest;
import com.toolshare.booking.dto.ProfileCompletionStatus;
import com.toolshare.booking.dto.ToolDetails;
import com.toolshare.booking.dto.UpdateBookingStatusRequest;
import com.toolshare.booking.event.NotificationEvent;
import com.toolshare.booking.event.NotificationPublisher;
import com.toolshare.booking.exception.ApiException;
import com.toolshare.booking.model.Booking;
import com.toolshare.booking.model.BookingStatus;
import com.toolshare.booking.repository.BookingRepository;
import com.toolshare.booking.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
public class BookingService {

    private static final Logger log = LoggerFactory.getLogger(BookingService.class);
    private static final long MAX_RENTAL_DAYS = 30;
    private static final long MAX_BOOKING_HORIZON_DAYS = 365;
    private static final Duration PENDING_HOLD_DURATION = Duration.ofMinutes(30);

    private final BookingRepository repository;
    private final ToolClient toolClient;
    private final UserClient userClient;
    private final NotificationPublisher notificationPublisher;
    private final NotificationService notificationService;

    public BookingService(
            BookingRepository repository,
            ToolClient toolClient,
            NotificationPublisher notificationPublisher,
            NotificationService notificationService
    ) {
        this(repository, toolClient, null, notificationPublisher, notificationService);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public BookingService(
            BookingRepository repository,
            ToolClient toolClient,
            UserClient userClient,
            NotificationPublisher notificationPublisher,
            NotificationService notificationService
    ) {
        this.repository = repository;
        this.toolClient = toolClient;
        this.userClient = userClient;
        this.notificationPublisher = notificationPublisher;
        this.notificationService = notificationService;
    }

    @Transactional
    public BookingResponse create(CreateBookingRequest request, CurrentUser currentUser, String bearerToken) {
        verifyUserHasMobileNumber(bearerToken);
        validateDates(request);
        ToolDetails tool = toolClient.getTool(request.toolId(), bearerToken);
        validateToolIsBookable(tool, currentUser);
        repository.lockToolForBooking(request.toolId());
        validateNoConflict(request);

        long days = ChronoUnit.DAYS.between(request.startDate(), request.endDate());
        String fulfillment = "DELIVERY".equalsIgnoreCase(request.fulfillmentMethod()) ? "DELIVERY" : "PICKUP";
        BigDecimal deliveryFee = "DELIVERY".equals(fulfillment) ? new BigDecimal("250.00") : BigDecimal.ZERO;
        if ("DELIVERY".equals(fulfillment) && (request.deliveryAddress() == null || request.deliveryAddress().isBlank())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "Delivery address is required for doorstep delivery");
        }
        String phone = request.contactPhone() == null ? null : request.contactPhone().trim();
        if (phone != null && !phone.isBlank()) {
            String digits = phone.replaceAll("\\D", "");
            if (digits.startsWith("91") && digits.length() > 10) digits = digits.substring(2);
            if (!digits.matches("^[6-9]\\d{9}$")) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "Enter a valid 10-digit Indian mobile number");
            }
            phone = "+91" + digits;
        }
        BigDecimal totalPrice = tool.pricePerDay().multiply(BigDecimal.valueOf(days));

        Booking booking = new Booking();
        booking.setToolId(tool.id());
        booking.setToolName(tool.name());
        booking.setToolImage(tool.firstImage());
        booking.setOwnerId(tool.ownerId());
        booking.setOwnerName(tool.ownerName() == null ? "Tool owner" : tool.ownerName());
        booking.setRenterId(currentUser.id());
        booking.setRenterName(currentUser.displayName().isBlank() ? currentUser.email() : currentUser.displayName());
        booking.setStartDate(request.startDate());
        booking.setEndDate(request.endDate());
        booking.setTotalPrice(totalPrice);
        booking.setSecurityDeposit(tool.securityDeposit());
        booking.setFulfillmentMethod(fulfillment);
        booking.setDeliveryAddress("DELIVERY".equals(fulfillment) ? request.deliveryAddress().trim() : null);
        booking.setContactPhone(phone);
        booking.setDeliveryFee(deliveryFee);
        booking.setPaymentStatus("PENDING");
        booking.setStatus(BookingStatus.PENDING);
        booking.setExpiresAt(Instant.now().plus(PENDING_HOLD_DURATION));

        Booking saved = repository.save(booking);

        // Notify Tool Owner in real time
        try {
            String title = "New Booking Request!";
            String body = saved.getRenterName() + " has requested to rent \"" + saved.getToolName() + "\" from " + saved.getStartDate() + " to " + saved.getEndDate() + " (Total: ₹" + saved.getTotalPrice() + ")";
            notificationService.createNotification(saved.getOwnerId(), "booking", title, body, saved.getId());
        } catch (Exception ex) {
            log.warn("Failed to save booking notification: {}", ex.getMessage());
        }

        notificationPublisher.publish(NotificationEvent.booking("BOOKING_CREATED", currentUser.id(), saved.getOwnerId(), saved.getId()));
        log.info("Created booking {} for tool {}", saved.getId(), saved.getToolId());
        return toResponse(saved);
    }

    private void verifyUserHasMobileNumber(String bearerToken) {
        if (userClient == null) {
            return;
        }
        ProfileCompletionStatus status = userClient.getProfileCompletionStatus(bearerToken);
        if (!status.profileCompleted() || status.mobileNumberRequired()) {
            throw new ApiException(
                    HttpStatus.PRECONDITION_REQUIRED,
                    "Please complete your profile by adding a valid mobile number before creating a booking"
            );
        }
    }

    @Scheduled(fixedDelayString = "${toolshare.bookings.expiry-check-ms:60000}")
    @Transactional
    public void expirePendingBookings() {
        int expired = repository.expirePendingBookings(Instant.now());
        if (expired > 0) log.info("Expired {} abandoned pending bookings", expired);
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> list(CurrentUser currentUser) {
        List<Booking> bookings = currentUser.isAdmin()
                ? repository.findAll()
                : repository.findByRenterIdOrOwnerIdOrderByCreatedAtDesc(currentUser.id(), currentUser.id());
        return bookings.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public BookingResponse get(UUID id, CurrentUser currentUser) {
        Booking booking = find(id);
        requireParticipantOrAdmin(booking, currentUser);
        return toResponse(booking);
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> myBookings(CurrentUser currentUser) {
        return repository.findByRenterIdOrderByCreatedAtDesc(currentUser.id()).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> ownerBookings(CurrentUser currentUser) {
        return repository.findByOwnerIdOrderByCreatedAtDesc(currentUser.id()).stream().map(this::toResponse).toList();
    }

    @Transactional
    public BookingResponse approve(UUID id, CurrentUser currentUser) {
        Booking booking = find(id);
        requireOwnerOrAdmin(booking, currentUser);
        requireStatus(booking, BookingStatus.PENDING);
        if (booking.getExpiresAt() != null && booking.getExpiresAt().isBefore(Instant.now())) {
            booking.setStatus(BookingStatus.EXPIRED);
            repository.save(booking);
            throw new ApiException(HttpStatus.CONFLICT, "Booking request has expired");
        }
        booking.setStatus(BookingStatus.APPROVED);
        Booking saved = repository.save(booking);

        try {
            notificationService.createNotification(
                    saved.getRenterId(),
                    "booking",
                    "Booking Approved! 🎉",
                    "Your booking request for \"" + saved.getToolName() + "\" was approved by the owner.",
                    saved.getId()
            );
        } catch (Exception ex) {
            log.warn("Failed to send approval notification: {}", ex.getMessage());
        }

        notificationPublisher.publish(NotificationEvent.booking("BOOKING_APPROVED", currentUser.id(), saved.getRenterId(), saved.getId()));
        return toResponse(saved);
    }

    @Transactional
    public BookingResponse reject(UUID id, CurrentUser currentUser) {
        Booking booking = find(id);
        requireOwnerOrAdmin(booking, currentUser);
        requireStatus(booking, BookingStatus.PENDING);
        booking.setStatus(BookingStatus.REJECTED);
        Booking saved = repository.save(booking);

        try {
            notificationService.createNotification(
                    saved.getRenterId(),
                    "booking",
                    "Booking Request Declined",
                    "Your booking request for \"" + saved.getToolName() + "\" was declined by the owner.",
                    saved.getId()
            );
        } catch (Exception ex) {
            log.warn("Failed to send rejection notification: {}", ex.getMessage());
        }

        notificationPublisher.publish(NotificationEvent.booking("BOOKING_REJECTED", currentUser.id(), saved.getRenterId(), saved.getId()));
        return toResponse(saved);
    }

    @Transactional
    public BookingResponse cancel(UUID id, CurrentUser currentUser) {
        Booking booking = find(id);
        requireParticipantOrAdmin(booking, currentUser);
        if (booking.getStatus() == BookingStatus.COMPLETED
                || booking.getStatus() == BookingStatus.CANCELLED
                || booking.getStatus() == BookingStatus.REJECTED
                || booking.getStatus() == BookingStatus.EXPIRED) {
            throw new ApiException(HttpStatus.CONFLICT, "Booking cannot be cancelled from status " + booking.getStatus());
        }
        if (booking.getStatus() == BookingStatus.ACTIVE && !currentUser.isAdmin()) {
            throw new ApiException(HttpStatus.CONFLICT, "Active rentals can only be cancelled by an admin");
        }
        booking.setStatus(BookingStatus.CANCELLED);
        if ("PAID".equals(booking.getPaymentStatus())) {
            booking.setPaymentStatus("REFUND_PENDING");
        }
        Booking saved = repository.save(booking);
        UUID recipient = currentUser.id().equals(saved.getRenterId()) ? saved.getOwnerId() : saved.getRenterId();

        try {
            notificationService.createNotification(
                    recipient,
                    "booking",
                    "Booking Cancelled",
                    "The booking for \"" + saved.getToolName() + "\" was cancelled.",
                    saved.getId()
            );
        } catch (Exception ex) {
            log.warn("Failed to send cancellation notification: {}", ex.getMessage());
        }

        notificationPublisher.publish(NotificationEvent.booking("BOOKING_CANCELLED", currentUser.id(), recipient, saved.getId()));
        return toResponse(saved);
    }

    @Transactional
    public BookingResponse complete(UUID id, CurrentUser currentUser) {
        Booking booking = find(id);
        requireOwnerOrAdmin(booking, currentUser);
        if (booking.getStatus() != BookingStatus.APPROVED && booking.getStatus() != BookingStatus.ACTIVE) {
            throw new ApiException(HttpStatus.CONFLICT, "Only approved or active bookings can be completed");
        }
        booking.setStatus(BookingStatus.COMPLETED);
        Booking saved = repository.save(booking);

        try {
            notificationService.createNotification(
                    saved.getRenterId(),
                    "review",
                    "Rental Completed! ⭐",
                    "Your rental of \"" + saved.getToolName() + "\" is complete. Please share your review!",
                    saved.getId()
            );
        } catch (Exception ex) {
            log.warn("Failed to send completion notification: {}", ex.getMessage());
        }

        notificationPublisher.publish(NotificationEvent.booking("BOOKING_COMPLETED", currentUser.id(), saved.getRenterId(), saved.getId()));
        return toResponse(saved);
    }

    @Transactional
    public BookingResponse updateStatus(UUID id, UpdateBookingStatusRequest request, CurrentUser currentUser) {
        return switch (request.status()) {
            case APPROVED -> approve(id, currentUser);
            case REJECTED -> reject(id, currentUser);
            case CANCELLED -> cancel(id, currentUser);
            case COMPLETED -> complete(id, currentUser);
            case ACTIVE -> setActive(id, currentUser);
            case PENDING, EXPIRED -> throw new ApiException(HttpStatus.CONFLICT, "Unsupported booking status transition");
        };
    }

    @Transactional
    public BookingResponse setActive(UUID id, CurrentUser currentUser) {
        Booking booking = find(id);
        requireOwnerOrAdmin(booking, currentUser);
        requireStatus(booking, BookingStatus.APPROVED);
        booking.setStatus(BookingStatus.ACTIVE);
        return toResponse(repository.save(booking));
    }

    @Transactional
    public BookingResponse markPaymentConfirmed(UUID id, CurrentUser currentUser) {
        Booking booking = find(id);
        requireParticipantOrAdmin(booking, currentUser);
        booking.setPaymentStatus("PAID");
        Booking saved = repository.save(booking);
        try {
            notificationService.createNotification(
                    saved.getOwnerId(),
                    "booking",
                    "Payment Received 💳",
                    saved.getRenterName() + " completed payment for \"" + saved.getToolName() + "\".",
                    saved.getId()
            );
        } catch (Exception ex) {
            log.warn("Failed to send payment notification: {}", ex.getMessage());
        }
        return toResponse(saved);
    }

    private void validateDates(CreateBookingRequest request) {
        if (!request.endDate().isAfter(request.startDate())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "End date must be after start date");
        }
        long rentalDays = ChronoUnit.DAYS.between(request.startDate(), request.endDate());
        if (rentalDays > MAX_RENTAL_DAYS) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "Bookings cannot exceed 30 days");
        }
        if (request.startDate().isAfter(LocalDate.now().plusDays(MAX_BOOKING_HORIZON_DAYS))) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "Bookings cannot start more than 365 days ahead");
        }
    }

    private void validateToolIsBookable(ToolDetails tool, CurrentUser currentUser) {
        if (tool.ownerId().equals(currentUser.id())) {
            throw new ApiException(HttpStatus.CONFLICT, "Users cannot book their own tool");
        }
        if (!tool.available() || !"ACTIVE".equals(tool.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "Tool is not available for booking");
        }
    }

    private void validateNoConflict(CreateBookingRequest request) {
        boolean conflict = repository.hasActiveConflict(
                request.toolId(),
                request.endDate(),
                request.startDate(),
                Instant.now()
        );
        if (conflict) {
            throw new ApiException(HttpStatus.CONFLICT, "Tool is already booked for the selected dates");
        }
    }

    @SuppressWarnings("null")
    private Booking find(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking not found"));
    }

    private void requireParticipantOrAdmin(Booking booking, CurrentUser currentUser) {
        if (!currentUser.isAdmin() && !booking.getRenterId().equals(currentUser.id()) && !booking.getOwnerId().equals(currentUser.id())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You do not have access to this booking");
        }
    }

    private void requireOwnerOrAdmin(Booking booking, CurrentUser currentUser) {
        if (!currentUser.isAdmin() && !booking.getOwnerId().equals(currentUser.id())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the owner or an admin can update this booking");
        }
    }

    private void requireStatus(Booking booking, BookingStatus expected) {
        if (booking.getStatus() != expected) {
            throw new ApiException(HttpStatus.CONFLICT, "Booking must be " + expected + " before this action");
        }
    }

    private BookingResponse toResponse(Booking booking) {
        return new BookingResponse(
                booking.getId(),
                booking.getToolId(),
                booking.getToolName(),
                booking.getToolImage(),
                booking.getOwnerId(),
                booking.getOwnerName(),
                booking.getRenterId(),
                booking.getRenterName(),
                booking.getStartDate(),
                booking.getEndDate(),
                booking.getTotalPrice(),
                booking.getSecurityDeposit(),
                booking.getFulfillmentMethod() != null ? booking.getFulfillmentMethod() : "PICKUP",
                booking.getDeliveryAddress(),
                booking.getContactPhone(),
                booking.getDeliveryFee() != null ? booking.getDeliveryFee() : BigDecimal.ZERO,
                booking.getPaymentStatus() != null ? booking.getPaymentStatus() : "PENDING",
                booking.getStatus(),
                booking.getCreatedAt(),
                booking.getUpdatedAt()
        );
    }
}

