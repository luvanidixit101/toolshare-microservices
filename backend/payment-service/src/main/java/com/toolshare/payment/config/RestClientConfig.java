package com.toolshare.payment.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class RestClientConfig {

    @Bean
    @SuppressWarnings("null")
    RestClient bookingRestClient(
            RestClient.Builder builder,
            @Value("${toolshare.services.booking-url:http://localhost:8084}") String bookingServiceUrl
    ) {
        return builder.baseUrl(bookingServiceUrl).build();
    }
}
