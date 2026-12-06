package com.toolshare.user.dto;

public record ProfileCompletionStatusResponse(
        boolean profileCompleted,
        boolean mobileNumberRequired,
        String mobileNumber
) {
}
