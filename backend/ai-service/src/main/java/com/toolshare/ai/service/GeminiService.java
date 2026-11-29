package com.toolshare.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.toolshare.ai.config.GeminiProperties;
import com.toolshare.ai.entity.AiMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class GeminiService {

    private static final Logger log = LoggerFactory.getLogger(GeminiService.class);

    private static final String GEMINI_BASE_URL =
            "https://generativelanguage.googleapis.com";

    private static final String GEMINI_PATH =
            "/v1beta/models/{model}:generateContent";

    private static final String BASE_SYSTEM_INSTRUCTION = """
            You are the AI assistant for the ToolShare platform.
            ToolShare is a peer-to-peer tool sharing and rental marketplace where owners list tools and renters book them.
            Answer tool availability, pricing, deposit, and location questions using ONLY the live platform listings provided below.
            If a tool is not listed below or live catalog data is unavailable, clearly tell the user to browse the Tools page rather than inventing prices.
            Keep answers concise, helpful, and direct.
            """;

    private final WebClient webClient;
    private final GeminiProperties properties;
    private final ObjectMapper objectMapper;
    private final String toolServiceUrl;

    public GeminiService(
            WebClient.Builder webClientBuilder,
            GeminiProperties properties,
            ObjectMapper objectMapper,
            @Value("${toolshare.services.tool-url:http://localhost:8083}") String toolServiceUrl
    ) {
        this.webClient = webClientBuilder
                .baseUrl(GEMINI_BASE_URL)
                .build();

        this.properties = properties;
        this.objectMapper = objectMapper;
        this.toolServiceUrl = toolServiceUrl;
    }

    @SuppressWarnings("null")
    public String generateResponse(List<AiMessage> history) {

        List<Map<String, Object>> contents = new ArrayList<>();

        int firstMessage = Math.max(0, history.size() - 20);
        for (AiMessage message : history.subList(firstMessage, history.size())) {

            String role = message.getRole() == AiMessage.Role.USER
                    ? "user"
                    : "model";

            Map<String, Object> part = Map.of(
                    "text",
                    message.getContent()
            );

            Map<String, Object> content = new HashMap<>();

            content.put("role", role);
            content.put("parts", List.of(part));

            contents.add(content);
        }

        String systemInstruction = BASE_SYSTEM_INSTRUCTION + "\n" + fetchLiveToolCatalog();

        Map<String, Object> requestBody = Map.of(
                "systemInstruction", Map.of(
                        "parts", List.of(
                                Map.of(
                                        "text",
                                        systemInstruction
                                )
                        )
                ),
                "contents", contents
        );

        String response = webClient
                .post()
                .uri(uriBuilder -> uriBuilder
                        .path(GEMINI_PATH)
                        .build(properties.model()))
                .header(
                        "x-goog-api-key",
                        properties.apiKey()
                )
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(requestBody)
                .retrieve()
                .onStatus(
                        HttpStatusCode::isError,
                        clientResponse -> clientResponse
                                .bodyToMono(String.class)
                                .map(errorBody ->
                                        new IllegalStateException(
                                                "Gemini API error: "
                                                        + clientResponse.statusCode()
                                                        + " - "
                                                        + errorBody
                                        )
                                )
                )
                .bodyToMono(String.class)
                .block(Duration.ofSeconds(20));

        return extractText(response);
    }

    private String extractText(String response) {

        try {
            JsonNode root = objectMapper.readTree(response);

            JsonNode textNode = root
                    .path("candidates")
                    .path(0)
                    .path("content")
                    .path("parts")
                    .path(0)
                    .path("text");

            if (textNode.isMissingNode()
                    || textNode.asText().isBlank()) {

                throw new IllegalStateException(
                        "Gemini returned an empty response: " + response
                );
            }

            return textNode.asText();

        } catch (Exception exception) {

            throw new IllegalStateException(
                    "Failed to parse Gemini response: " + response,
                    exception
            );
        }
    }

    private String fetchLiveToolCatalog() {
        try {
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(toolServiceUrl + "/api/tools?size=20"))
                    .timeout(Duration.ofSeconds(4))
                    .GET()
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                return "Live Tool Listings: Unavailable (tool-service returned HTTP " + response.statusCode() + ").";
            }
            JsonNode root = objectMapper.readTree(response.body());
            JsonNode items = root.has("items") ? root.path("items") : root.path("data");
            if (!items.isArray() || items.isEmpty()) {
                return "Live Tool Listings: No tools are currently listed on the platform.";
            }
            StringBuilder sb = new StringBuilder("Live Tool Listings currently on ToolShare:\n");
            for (JsonNode t : items) {
                String name = t.path("name").asText("Tool");
                String category = t.path("category").asText("General");
                String price = t.path("pricePerDay").asText("0");
                String deposit = t.path("securityDeposit").asText("0");
                String location = t.path("location").asText("Unknown");
                boolean available = t.path("available").asBoolean(true);
                sb.append("- ").append(name)
                        .append(" [").append(category).append("]")
                        .append(": ₹").append(price).append("/day")
                        .append(" (Deposit: ₹").append(deposit)
                        .append(", Location: ").append(location)
                        .append(", Available: ").append(available ? "Yes" : "No")
                        .append(")\n");
            }
            return sb.toString();
        } catch (Exception ex) {
            log.warn("Could not fetch live tools from tool-service: {}", ex.getMessage());
            return "Live Tool Listings: Temporarily unavailable.";
        }
    }
}
