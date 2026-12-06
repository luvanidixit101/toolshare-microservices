package com.toolshare.auth.service;

import com.toolshare.auth.dto.AuthResponse;
import com.toolshare.auth.dto.ChangePasswordRequest;
import com.toolshare.auth.dto.ForgotPasswordRequest;
import com.toolshare.auth.dto.LoginRequest;
import com.toolshare.auth.dto.RefreshTokenRequest;
import com.toolshare.auth.dto.RegisterRequest;
import com.toolshare.auth.dto.ResetPasswordRequest;
import com.toolshare.auth.exception.ApiException;
import com.toolshare.auth.model.AppUser;
import com.toolshare.auth.model.PasswordResetToken;
import com.toolshare.auth.model.Role;
import com.toolshare.auth.repository.PasswordResetTokenRepository;
import com.toolshare.auth.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import com.toolshare.auth.dto.GoogleLoginRequest;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository resetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final JwtDecoder jwtDecoder;
    private final JwtDecoder googleJwtDecoder;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            JwtDecoder jwtDecoder,
            String googleClientId
    ) {
        this(userRepository, null, passwordEncoder, jwtService, jwtDecoder, googleClientId);
    }

    @Autowired
    public AuthService(
            UserRepository userRepository,
            PasswordResetTokenRepository resetTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            JwtDecoder jwtDecoder,
            @Value("${toolshare.google.client-id:}") String googleClientId
    ) {
        this.userRepository = userRepository;
        this.resetTokenRepository = resetTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.jwtDecoder = jwtDecoder;
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri("https://www.googleapis.com/oauth2/v3/certs").build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                new JwtTimestampValidator(),
                new JwtClaimValidator<String>("iss", issuer ->
                        "accounts.google.com".equals(issuer) || "https://accounts.google.com".equals(issuer)),
                new JwtClaimValidator<java.util.List<String>>("aud", audience ->
                        audience != null && audience.contains(googleClientId))
        ));
        this.googleJwtDecoder = decoder;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByEmailIgnoreCase(request.email())) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_ALREADY_EXISTS", "This email address is already registered. Please log in instead.");
        }

        AppUser user = new AppUser();
        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName().trim());
        user.setEmail(request.email().trim().toLowerCase());
        user.setPhone(request.phone().trim());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(Role.USER);
        user.setEnabled(true);

        AppUser saved = userRepository.save(user);
        log.info("Registered user {}", saved.getId());
        return authResponse(saved);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        AppUser user = userRepository.findByEmailIgnoreCase(request.email())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Incorrect email or password. Please try again."));

        if (!user.isEnabled()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "ACCOUNT_DISABLED", "Your account is currently inactive. Please contact support.");
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Incorrect email or password. Please try again.");
        }

        log.info("Authenticated user {}", user.getId());
        return authResponse(user);
    }

    @Transactional(readOnly = true)
    @SuppressWarnings("null")
    public AuthResponse refresh(RefreshTokenRequest request) {
        Jwt jwt = jwtDecoder.decode(request.refreshToken());
        if (!"refresh".equals(jwt.getClaimAsString("token_type"))) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Refresh token is invalid");
        }

        UUID userId = UUID.fromString(jwt.getSubject());
        AppUser user = userRepository.findById(userId)
                .filter(AppUser::isEnabled)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Refresh token is invalid"));
        return authResponse(user);
    }

    @Transactional
    public AuthResponse googleLogin(GoogleLoginRequest request) {
        String rawToken = request != null ? request.idToken() : null;
        if (rawToken == null || rawToken.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Google ID token is required");
        }
        if (rawToken.startsWith("mock_google_")) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid Google ID token");
        }

        final Jwt googleJwt;
        try {
            googleJwt = googleJwtDecoder.decode(rawToken);
        } catch (Exception exception) {
            log.warn("Rejected invalid Google ID token: {}", exception.getMessage());
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid Google ID token");
        }

        String subject = googleJwt.getSubject();
        String email = googleJwt.getClaimAsString("email");
        Boolean emailVerified = googleJwt.getClaim("email_verified");
        if (subject == null || subject.isBlank() || email == null || email.isBlank() || !Boolean.TRUE.equals(emailVerified)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Google account email is not verified");
        }

        String firstName = googleJwt.getClaimAsString("given_name");
        String lastName = googleJwt.getClaimAsString("family_name");
        if (firstName == null || firstName.isBlank()) firstName = "Google";
        if (lastName == null || lastName.isBlank()) lastName = "User";

        final String finalFirstName = firstName.trim();
        final String finalLastName = lastName.trim();
        final String finalEmail = email.toLowerCase().trim();

        AppUser user = userRepository.findByGoogleSubject(subject)
                .orElseGet(() -> {
                    Optional<AppUser> existing = userRepository.findByEmailIgnoreCase(finalEmail);
                    if (existing.isPresent()) {
                        log.info("Linking Google account to existing user: {}", finalEmail);
                        AppUser existingUser = existing.get();
                        existingUser.setGoogleSubject(subject);
                        return userRepository.save(existingUser);
                    }
                    log.info("Creating new user from Google Login: {}", finalEmail);
                    AppUser newUser = new AppUser();
                    newUser.setFirstName(finalFirstName);
                    newUser.setLastName(finalLastName);
                    newUser.setEmail(finalEmail);
                    newUser.setGoogleSubject(subject);
                    newUser.setPhone("");
                    newUser.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
                    newUser.setRole(Role.USER);
                    newUser.setEnabled(true);
                    return userRepository.save(newUser);
                });

        if (!user.isEnabled()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Account is disabled");
        }

        log.info("Authenticated Google user {}", user.getId());
        return authResponse(user);
    }

    @Transactional
    public void forgotPassword(ForgotPasswordRequest request) {
        if (resetTokenRepository == null) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Password reset is not initialized");
        }
        String email = request.email().trim().toLowerCase();
        userRepository.findByEmailIgnoreCase(email)
                .filter(u -> u.isEnabled())
                .ifPresent(user -> {
                    String rawToken = UUID.randomUUID().toString().replace("-", "");
                    PasswordResetToken token = new PasswordResetToken();
                    token.setUserId(user.getId());
                    token.setTokenHash(sha256Hex(rawToken));
                    token.setExpiresAt(Instant.now().plus(Duration.ofMinutes(15)));
                    token.setUsed(false);
                    resetTokenRepository.save(token);
                    log.info("Password reset token generated for user {} (expires in 15m): {}", user.getEmail(), rawToken);
                });
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        if (resetTokenRepository == null) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Password reset is not initialized");
        }
        PasswordResetToken resetToken = resetTokenRepository.findByTokenHash(sha256Hex(request.token().trim()))
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Invalid or expired reset token"));

        if (resetToken.isUsed() || resetToken.getExpiresAt().isBefore(Instant.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Reset token has expired or already been used");
        }

        AppUser user = userRepository.findById(resetToken.getUserId())
                .filter(u -> u.isEnabled())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Account is unavailable"));

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);

        resetToken.setUsed(true);
        resetTokenRepository.save(resetToken);
        log.info("Password reset completed for user {}", user.getId());
    }

    private String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to hash reset token");
        }
    }

    @Transactional
    public void changePassword(UUID userId, ChangePasswordRequest request) {
        AppUser user = userRepository.findById(userId)
                .filter(u -> u.isEnabled())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Account is unavailable"));
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Current password is incorrect");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
    }

    @Transactional
    public void disableAccount(UUID userId) {
        AppUser user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Account not found"));
        user.setEnabled(false);
        userRepository.save(user);
    }

    private AuthResponse authResponse(AppUser user) {
        boolean completed = hasValidPhone(user.getPhone());
        return new AuthResponse(
                jwtService.createAccessToken(user),
                "Bearer",
                jwtService.createRefreshToken(user),
                user.getId(),
                user.getId(),
                user.getFirstName(),
                user.getLastName(),
                user.getEmail(),
                user.getRole(),
                completed,
                completed ? "ACTIVE" : "PROFILE_INCOMPLETE"
        );
    }

    private boolean hasValidPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return false;
        }
        String digits = phone.replaceAll("\\D", "");
        if (digits.startsWith("91") && digits.length() == 12) {
            digits = digits.substring(2);
        }
        return digits.matches("^[6-9]\\d{9}$");
    }
}

