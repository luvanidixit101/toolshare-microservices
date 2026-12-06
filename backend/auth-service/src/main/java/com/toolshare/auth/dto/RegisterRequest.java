package com.toolshare.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "Please enter your first name.") @Size(max = 80) String firstName,
        @NotBlank(message = "Please enter your last name.") @Size(max = 80) String lastName,
        @NotBlank(message = "Please enter your email address.") @Email(message = "Please enter a valid email address.") @Size(max = 160) String email,
        @NotBlank(message = "Please enter your mobile number.") @Pattern(regexp = "^(\\+91[\\s-]?)?[6-9]\\d{9}$|^[0-9+\\-()\\s]{10,20}$", message = "Please enter a valid 10-digit mobile number.") String phone,
        @NotBlank(message = "Please create a password.") @Size(min = 8, max = 120, message = "Your password must contain at least 8 characters.") String password
) {
}

