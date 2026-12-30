package com.makebot.crm.gmail;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.makebot.crm.emailaccount.EmailAccountException;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
class GoogleHttp {
    private final ObjectMapper mapper;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    GoogleHttp(ObjectMapper mapper) { this.mapper = mapper; }

    JsonNode form(String url, Map<String, String> fields) {
        String body = fields.entrySet().stream()
                .map(pair -> encode(pair.getKey()) + "=" + encode(pair.getValue()))
                .collect(Collectors.joining("&"));
        return post(url, "application/x-www-form-urlencoded", body, null);
    }

    JsonNode json(String url, String body, String bearer) {
        return post(url, "application/json", body, bearer);
    }

    private JsonNode post(String url, String type, String body, String bearer) {
        try {
            var request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
                    .header("Content-Type", type).POST(HttpRequest.BodyPublishers.ofString(body));
            if (bearer != null) request.header("Authorization", "Bearer " + bearer);
            var response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status >= 200 && status < 300) {
                return response.body().isBlank() ? mapper.createObjectNode() : mapper.readTree(response.body());
            }
            // Read only the fixed OAuth error code. Never preserve Google response bodies in exceptions.
            if (status == 400 && "invalid_grant".equals(mapper.readTree(response.body()).path("error").asText())) {
                throw new EmailAccountException(HttpStatus.CONFLICT, "GMAIL_RECONNECT", "Reconnect Gmail");
            }
            throw switch (status) {
                case 401 -> new EmailAccountException(HttpStatus.CONFLICT, "GMAIL_RECONNECT", "Reconnect Gmail");
                case 403 -> new EmailAccountException(HttpStatus.FORBIDDEN, "GMAIL_PERMISSION_DENIED",
                        "Google denied Gmail access. Check account permissions or reconnect Gmail.");
                case 429 -> new EmailAccountException(HttpStatus.TOO_MANY_REQUESTS, "GMAIL_RATE_LIMIT",
                        "Gmail is rate limiting requests. Wait and try again.");
                default -> unavailable();
            };
        } catch (IOException | IllegalArgumentException ex) {
            throw unavailable();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw unavailable();
        }
    }

    static EmailAccountException unavailable() {
        return new EmailAccountException(HttpStatus.BAD_GATEWAY, "GMAIL_UNAVAILABLE",
                "Google could not complete the request. Try again later.");
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
