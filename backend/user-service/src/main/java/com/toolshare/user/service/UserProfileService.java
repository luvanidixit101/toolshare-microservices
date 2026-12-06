package com.toolshare.user.service;

import com.toolshare.user.dto.ChangePasswordRequest;
import com.toolshare.user.dto.CompleteProfileRequest;
import com.toolshare.user.dto.CompleteProfileResponse;
import com.toolshare.user.dto.MobileAvailabilityResponse;
import com.toolshare.user.dto.PreferencesRequest;
import com.toolshare.user.dto.ProfileCompletionStatusResponse;
import com.toolshare.user.dto.UpdateProfileRequest;
import com.toolshare.user.dto.UserProfileResponse;
import com.toolshare.user.exception.ApiException;
import com.toolshare.user.model.UserProfile;
import com.toolshare.user.repository.UserProfileRepository;
import com.toolshare.user.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class UserProfileService {

    private static final Logger log = LoggerFactory.getLogger(UserProfileService.class);

    private final UserProfileRepository repository;

    public UserProfileService(UserProfileRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public UserProfileResponse getMe(CurrentUser currentUser) {
        return toResponse(getOrCreate(currentUser));
    }

    @Transactional(readOnly = true)
    @SuppressWarnings("null")
    public UserProfileResponse getById(UUID id) {
        return repository.findById(id)
                .map(this::toResponse)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User profile not found"));
    }

    @Transactional
    public UserProfileResponse updateMe(CurrentUser currentUser, UpdateProfileRequest request) {
        UserProfile profile = getOrCreate(currentUser);
        applyUpdate(profile, request, false);
        log.info("Updated profile {}", profile.getId());
        return toResponse(repository.save(profile));
    }

    @Transactional
    public UserProfileResponse patchMe(CurrentUser currentUser, UpdateProfileRequest request) {
        UserProfile profile = getOrCreate(currentUser);
        applyUpdate(profile, request, true);
        log.info("Patched profile {}", profile.getId());
        return toResponse(repository.save(profile));
    }

    @Transactional
    @SuppressWarnings("null")
    public void deleteMe(CurrentUser currentUser) {
        repository.deleteById(currentUser.id());
        log.info("Deleted profile {}", currentUser.id());
    }

    @Transactional
    public Map<String, String> updatePreferences(CurrentUser currentUser, PreferencesRequest request) {
        UserProfile profile = getOrCreate(currentUser);
        profile.setPreferences(new HashMap<>(request.preferences()));
        repository.save(profile);
        return profile.getPreferences();
    }

    @Transactional
    public Map<String, String> getPreferences(CurrentUser currentUser) {
        return getOrCreate(currentUser).getPreferences();
    }

    @Transactional
    public CompleteProfileResponse completeProfile(CurrentUser currentUser, CompleteProfileRequest request) {
        UserProfile profile = getOrCreate(currentUser);
        String normalized = normalizeIndianMobile(request.mobileNumber());
        if (repository.existsByPhoneAndIdNot(normalized, currentUser.id())) {
            throw new ApiException(HttpStatus.CONFLICT, "This mobile number is already registered with another account");
        }
        profile.setPhone(normalized);
        profile.setProfileCompleted(true);
        repository.save(profile);
        log.info("Completed profile with mobile number for user {}", profile.getId());
        return new CompleteProfileResponse(true, "Profile completed successfully", true, normalized);
    }

    @Transactional
    public ProfileCompletionStatusResponse getCompletionStatus(CurrentUser currentUser) {
        UserProfile profile = getOrCreate(currentUser);
        boolean completed = hasValidPhone(profile);
        if (completed && !profile.isProfileCompleted()) {
            profile.setProfileCompleted(true);
            repository.save(profile);
        }
        return new ProfileCompletionStatusResponse(
                completed,
                !completed,
                completed ? profile.getPhone() : null
        );
    }

    @Transactional(readOnly = true)
    public MobileAvailabilityResponse checkMobileAvailability(String mobileNumber, CurrentUser currentUser) {
        String normalized = normalizeIndianMobile(mobileNumber);
        boolean taken = currentUser != null
                ? repository.existsByPhoneAndIdNot(normalized, currentUser.id())
                : repository.existsByPhone(normalized);
        return new MobileAvailabilityResponse(
                !taken,
                normalized,
                taken ? "This mobile number is already in use" : "Mobile number is available"
        );
    }

    public void changePassword(ChangePasswordRequest request) {
        throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "Password changes must be completed through the Auth Service credentials flow");
    }

    @SuppressWarnings("null")
    private UserProfile getOrCreate(CurrentUser currentUser) {
        return repository.findById(currentUser.id())
                .or(() -> currentUser.email() == null ? java.util.Optional.empty() : repository.findByEmailIgnoreCase(currentUser.email()))
                .orElseGet(() -> {
                    UserProfile profile = new UserProfile();
                    profile.setId(currentUser.id());
                    profile.setEmail(currentUser.email());
                    profile.setFirstName(defaultString(currentUser.firstName(), "ToolShare"));
                    profile.setLastName(defaultString(currentUser.lastName(), "User"));
                    profile.setPreferences(defaultPreferences());
                    log.info("Created profile shell for user {}", currentUser.id());
                    return repository.save(profile);
                });
    }

    private void applyUpdate(UserProfile profile, UpdateProfileRequest request, boolean partial) {
        if (!partial || request.firstName() != null) {
            profile.setFirstName(defaultString(request.firstName(), profile.getFirstName()));
        }
        if (!partial || request.lastName() != null) {
            profile.setLastName(defaultString(request.lastName(), profile.getLastName()));
        }
        if (!partial || request.phone() != null) {
            if (request.phone() == null || request.phone().isBlank()) {
                if (!partial) {
                    throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "Mobile number is required");
                }
            } else {
                String normalized = normalizeIndianMobile(request.phone());
                if (repository.existsByPhoneAndIdNot(normalized, profile.getId())) {
                    throw new ApiException(HttpStatus.CONFLICT, "This mobile number is already registered with another account");
                }
                profile.setPhone(normalized);
                profile.setProfileCompleted(true);
            }
        }
        if (!partial || request.location() != null) {
            profile.setLocation(request.location());
        }
        if (!partial || request.bio() != null) {
            profile.setBio(request.bio());
        }
        if (!partial || request.avatarUrl() != null) {
            profile.setAvatarUrl(request.avatarUrl());
        }
    }

    private UserProfileResponse toResponse(UserProfile profile) {
        boolean completed = hasValidPhone(profile);
        return new UserProfileResponse(
                profile.getId(),
                profile.getFirstName(),
                profile.getLastName(),
                profile.getEmail(),
                profile.getPhone(),
                profile.getLocation(),
                profile.getBio(),
                profile.getAvatarUrl(),
                profile.getRating(),
                profile.getReviewCount(),
                profile.getMemberSince(),
                profile.getPreferences(),
                completed
        );
    }

    private boolean hasValidPhone(UserProfile profile) {
        if (profile.getPhone() == null || profile.getPhone().isBlank()) {
            return false;
        }
        String digits = profile.getPhone().replaceAll("\\D", "");
        if (digits.startsWith("91") && digits.length() == 12) {
            digits = digits.substring(2);
        }
        return digits.matches("^[6-9]\\d{9}$");
    }

    private String normalizeIndianMobile(String rawPhone) {
        if (rawPhone == null || rawPhone.isBlank()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "Mobile number is required");
        }
        String digits = rawPhone.replaceAll("\\D", "");
        if (digits.startsWith("91") && digits.length() == 12) {
            digits = digits.substring(2);
        } else if (digits.startsWith("0") && digits.length() == 11) {
            digits = digits.substring(1);
        }
        if (!digits.matches("^[6-9]\\d{9}$")) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "Enter a valid 10-digit Indian mobile number");
        }
        return "+91" + digits;
    }

    private String defaultString(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private Map<String, String> defaultPreferences() {
        Map<String, String> preferences = new HashMap<>();
        preferences.put("emailNotifications", "true");
        preferences.put("bookingUpdates", "true");
        preferences.put("messageNotifications", "true");
        return preferences;
    }
}

