package com.toolshare.user.dto;

public record CompleteProfileResponse(
        boolean success,
        String message,
        boolean profileCompleted,
        String mobileNumber
) {
}
