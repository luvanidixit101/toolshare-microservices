package com.toolshare.user.dto;

public record MobileAvailabilityResponse(
        boolean available,
        String mobileNumber,
        String message
) {
}
