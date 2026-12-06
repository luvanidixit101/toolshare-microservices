package com.toolshare.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record CompleteProfileRequest(
        @NotBlank(message = "Mobile number is required")
        @Pattern(
                regexp = "^(\\+91[\\s-]?)?[6-9]\\d{9}$",
                message = "Enter a valid 10-digit Indian mobile number (e.g. +919876543210)"
        )
        String mobileNumber
) {
}
