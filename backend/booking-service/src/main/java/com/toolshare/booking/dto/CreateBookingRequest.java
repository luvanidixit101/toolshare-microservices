package com.toolshare.booking.dto;

import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

public record CreateBookingRequest(
        @NotNull UUID toolId,
        @NotNull @FutureOrPresent LocalDate startDate,
        @NotNull @FutureOrPresent LocalDate endDate,
        @Size(max = 20) String fulfillmentMethod,
        @Size(max = 500) String deliveryAddress,
        @Size(max = 20) String contactPhone
) {
    public CreateBookingRequest(UUID toolId, LocalDate startDate, LocalDate endDate) {
        this(toolId, startDate, endDate, "PICKUP", null, null);
    }
}

