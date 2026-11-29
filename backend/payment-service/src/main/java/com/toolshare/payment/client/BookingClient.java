package com.toolshare.payment.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.UUID;

@Component
public class BookingClient {

    private static final Logger log = LoggerFactory.getLogger(BookingClient.class);

    private final RestClient bookingRestClient;

    public BookingClient(RestClient bookingRestClient) {
        this.bookingRestClient = bookingRestClient;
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
