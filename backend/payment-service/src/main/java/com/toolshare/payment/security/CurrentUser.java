package com.toolshare.payment.security;

import org.springframework.security.oauth2.jwt.Jwt;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

public record CurrentUser(
        UUID id,
        String email,
        String firstName,
        String lastName,
        String role
) {
    public static CurrentUser from(Jwt jwt) {
        if (jwt == null) {
            return new CurrentUser(null, null, null, null, "USER");
        }
        UUID id = null;
        String sub = jwt.getSubject();
        if (sub != null && !sub.isBlank()) {
            try {
                id = UUID.fromString(sub);
            } catch (Exception e) {
                id = UUID.nameUUIDFromBytes(sub.getBytes(StandardCharsets.UTF_8));
            }
        }
        return new CurrentUser(
                id,
                jwt.getClaimAsString("email"),
                jwt.getClaimAsString("firstName"),
                jwt.getClaimAsString("lastName"),
                jwt.getClaimAsString("role")
        );
    }

    public boolean isAdmin() {
        return "ADMIN".equalsIgnoreCase(role);
    }

    public String displayName() {
        return ((firstName == null ? "" : firstName) + " " + (lastName == null ? "" : lastName)).trim();
    }
}
