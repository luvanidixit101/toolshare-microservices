package com.toolshare.booking.dto;

public record ProfileCompletionStatus(
        boolean profileCompleted,
        boolean mobileNumberRequired,
        String mobileNumber
) {
}
