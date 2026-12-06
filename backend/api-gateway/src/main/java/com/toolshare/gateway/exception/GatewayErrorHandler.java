package com.toolshare.gateway.exception;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
@Order(-2)
public class GatewayErrorHandler implements ErrorWebExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GatewayErrorHandler.class);
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    @SuppressWarnings("null")
    public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
        HttpStatus status = HttpStatus.SERVICE_UNAVAILABLE;
        String errorCode = "SERVICE_UNAVAILABLE";
        String message = "ToolShare is temporarily unavailable. Please try again later.";

        if (ex instanceof ResponseStatusException rse) {
            int code = rse.getStatusCode().value();
            status = HttpStatus.resolve(code) != null ? HttpStatus.resolve(code) : HttpStatus.BAD_GATEWAY;
            if (code == 404) {
                errorCode = "RESOURCE_NOT_FOUND";
                message = "The requested information could not be found.";
            } else if (code == 401) {
                errorCode = "AUTHENTICATION_REQUIRED";
                message = "Your session has expired. Please log in again.";
            } else if (code == 403) {
                errorCode = "ACCESS_DENIED";
                message = "You don't have permission to perform this action.";
            } else if (code == 502) {
                errorCode = "BAD_GATEWAY";
                message = "The service is temporarily unavailable. Please try again.";
            }
        }

        String path = exchange.getRequest().getPath().value();
        log.error("[api-gateway] {} -> {} ({})", path, status.value(), ex.getClass().getSimpleName(), ex);

        exchange.getResponse().setStatusCode(status);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("message", message);
        body.put("errorCode", errorCode);
        body.put("timestamp", Instant.now().toString());

        byte[] bytes;
        try {
            bytes = objectMapper.writeValueAsBytes(body);
        } catch (Exception e) {
            bytes = ("{\"success\":false,\"message\":\"" + message + "\"}").getBytes(StandardCharsets.UTF_8);
        }
        DataBuffer buffer = exchange.getResponse().bufferFactory().wrap(bytes);
        return exchange.getResponse().writeWith(Mono.just(buffer));
    }
}
