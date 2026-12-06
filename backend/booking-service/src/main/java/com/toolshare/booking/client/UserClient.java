package com.toolshare.booking.client;

import com.toolshare.booking.dto.ProfileCompletionStatus;
import com.toolshare.booking.exception.ApiException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
public class UserClient {

    private final RestClient userRestClient;

    public UserClient(RestClient userRestClient) {
        this.userRestClient = userRestClient;
    }

    public ProfileCompletionStatus getProfileCompletionStatus(String bearerToken) {
        try {
            ProfileCompletionStatus response = userRestClient.get()
                    .uri("/api/users/profile/completion-status")
                    .headers(headers -> {
                        if (bearerToken != null && !bearerToken.isBlank()) {
                            headers.set(HttpHeaders.AUTHORIZATION, bearerToken);
                        }
                    })
                    .retrieve()
                    .body(ProfileCompletionStatus.class);

            if (response == null) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "User Service returned an empty response");
            }
            return response;
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 401 || ex.getStatusCode().value() == 403) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "Authentication required to verify user profile");
            }
            throw new ApiException(HttpStatus.BAD_GATEWAY, "User Service is unavailable");
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "User Service is unreachable");
        }
    }
}
