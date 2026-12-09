package io.github.astroryan.commerce.cafe24.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.cafe24.Cafe24App;
import io.github.astroryan.commerce.cafe24.http.Cafe24Urls;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.http.ErrorDecoder;
import io.github.astroryan.commerce.http.HttpCall;
import io.github.astroryan.commerce.http.HttpResult;
import io.github.astroryan.commerce.http.HttpTransport;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The token endpoint of a mall, {@code POST /api/v2/oauth/token}: the app authenticates with HTTP
 * Basic, the grant is a form body. Used for the code exchange and for the refresh.
 */
final class Cafe24TokenEndpoint {

    /**
     * The errors that mean the grant is gone and the merchant must authorize again: a used or
     * expired code, an expired or already rotated refresh token.
     */
    private static final Set<String> GRANT_LOST = Set.of("invalid_grant", "invalid_token");

    /**
     * The zone of {@code expires_at} and {@code refresh_token_expires_at}, which carry no offset.
     * It is used only when the response has no {@code issued_at}; with one, the lifetimes are the
     * differences to it, whatever the zone is.
     */
    private static final ZoneId EXPIRY_ZONE = ZoneId.of("Asia/Seoul");

    private final Cafe24App app;
    private final Cafe24Urls urls;
    private final HttpTransport transport;
    private final ObjectMapper mapper;
    private final Clock clock;

    Cafe24TokenEndpoint(Cafe24App app, Cafe24Urls urls, HttpTransport transport, ObjectMapper mapper, Clock clock) {
        this.app = app;
        this.urls = urls;
        this.transport = transport;
        this.mapper = mapper;
        this.clock = clock;
    }

    /**
     * @param grant the form fields of the grant, starting with {@code grant_type}
     * @return the token pair. It fails with kind {@code REAUTHORIZATION_REQUIRED} when Cafe24
     *         rejects the grant itself, and with the kind of the HTTP status or {@code TRANSPORT}
     *         otherwise.
     */
    Mono<StoreToken> request(StoreRef store, Map<String, String> grant) {
        return Mono.defer(() -> {
            String credentials = app.clientId() + ":" + app.clientSecret();
            HttpCall call = new HttpCall("POST", URI.create(urls.oauth(store, "token")), Map.of(
                "Authorization", List.of("Basic " + Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8))),
                "Content-Type", List.of("application/x-www-form-urlencoded"),
                "Accept", List.of("application/json")),
                form(grant).getBytes(StandardCharsets.UTF_8));
            return transport.exchange(call)
                .onErrorMap(error -> !(error instanceof CommerceException), error -> CommerceException
                    .builder(ErrorKind.TRANSPORT, "No response from the token endpoint of " + store + ": " + error)
                    .store(store).cause(error).build())
                .map(result -> read(store, result));
        });
    }

    static String form(Map<String, String> fields) {
        return fields.entrySet().stream()
            .map(field -> encode(field.getKey()) + "=" + encode(field.getValue()))
            .collect(Collectors.joining("&"));
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private StoreToken read(StoreRef store, HttpResult result) {
        JsonNode body;
        try {
            body = mapper.readTree(result.body());
        } catch (IOException e) {
            body = mapper.missingNode();
        }
        if (!result.isSuccess() || !body.hasNonNull("access_token")) {
            // RFC 6749: {"error": "invalid_grant", "error_description": "..."}
            String code = body.path("error").asText(null);
            ErrorKind kind = GRANT_LOST.contains(code) ? ErrorKind.REAUTHORIZATION_REQUIRED
                : result.isSuccess() ? ErrorKind.SERVER : ErrorKind.ofHttpStatus(result.status());
            throw CommerceException
                .builder(kind, "The token endpoint of " + store + " answered HTTP " + result.status()
                    + (code != null ? ", " + code + ": " + body.path("error_description").asText("") : ""))
                .store(store).httpStatus(result.status()).platformCode(code).rawBody(result.bodyText())
                .requestId(result.header("X-Trace-ID"))
                .retryAfter(ErrorDecoder.retryAfter(result))
                .build();
        }
        Instant now = clock.instant();
        LocalDateTime issuedAt = time(body, "issued_at");
        Set<String> scopes = new LinkedHashSet<>();
        body.path("scopes").forEach(scope -> scopes.add(scope.asText()));
        return new StoreToken(body.get("access_token").asText(), expiry(time(body, "expires_at"), issuedAt, now),
            body.path("refresh_token").asText(null), expiry(time(body, "refresh_token_expires_at"), issuedAt, now),
            scopes);
    }

    private static LocalDateTime time(JsonNode body, String field) {
        try {
            return LocalDateTime.parse(body.path(field).asText(""));
        } catch (DateTimeParseException e) {
            // A new pair must never be lost over a timestamp: without an expiry the access token is
            // used until Cafe24 answers 401, which causes the refresh
            return null;
        }
    }

    private static Instant expiry(LocalDateTime expiresAt, LocalDateTime issuedAt, Instant now) {
        if (expiresAt == null) {
            return null;
        }
        return issuedAt != null ? now.plus(Duration.between(issuedAt, expiresAt)) : expiresAt.atZone(EXPIRY_ZONE).toInstant();
    }
}
