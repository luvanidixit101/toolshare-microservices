package com.toolshare.payment.client;

import com.toolshare.payment.dto.ApiResponse;
import com.toolshare.payment.exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.util.UUID;

@Component
public class BookingClient {

    private static final Logger log = LoggerFactory.getLogger(BookingClient.class);

    public record BookingSummary(
            UUID id,
            UUID ownerId,
            UUID renterId,
            BigDecimal totalPrice,
            BigDecimal securityDeposit,
            BigDecimal deliveryFee,
            String status
    ) {
        public BigDecimal expectedTotal() {
            BigDecimal rent = totalPrice == null ? BigDecimal.ZERO : totalPrice;
            BigDecimal deposit = securityDeposit == null ? BigDecimal.ZERO : securityDeposit;
            BigDecimal delivery = deliveryFee == null ? BigDecimal.ZERO : deliveryFee;
            return rent.add(deposit).add(delivery);
        }
    }

    private final RestClient bookingRestClient;

    public BookingClient(RestClient bookingRestClient) {
        this.bookingRestClient = bookingRestClient;
    }

    public BookingSummary getBooking(UUID bookingId, String bearerToken) {
        try {
            ApiResponse<BookingSummary> response = bookingRestClient.get()
                    .uri("/api/bookings/{id}", bookingId)
                    .headers(headers -> {
                        if (bearerToken != null && !bearerToken.isBlank()) {
                            headers.set(HttpHeaders.AUTHORIZATION, bearerToken);
                        }
                    })
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {
                    });
            if (response == null || response.data() == null) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "Booking Service returned an empty response");
            }
            return response.data();
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                throw new ApiException(HttpStatus.NOT_FOUND, "Booking not found");
            }
            if (ex.getStatusCode().value() == 403) {
                throw new ApiException(HttpStatus.FORBIDDEN, "You do not have access to this booking");
            }
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Booking Service is unavailable");
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Booking Service is unreachable");
        }
    }

    public void notifyPaymentConfirmed(UUID bookingId, String bearerToken) {
        if (bookingId == null) return;
        try {
            bookingRestClient.patch()
                    .uri("/api/bookings/{id}/payment-confirmed", bookingId)
                    .headers(headers -> {
                        if (bearerToken != null && !bearerToken.isBlank()) {
                            headers.set(HttpHeaders.AUTHORIZATION, bearerToken);
                        }
                    })
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            log.warn("Could not sync payment confirmation to booking-service for booking {}: {}", bookingId, ex.getMessage());
        }
    }
}
