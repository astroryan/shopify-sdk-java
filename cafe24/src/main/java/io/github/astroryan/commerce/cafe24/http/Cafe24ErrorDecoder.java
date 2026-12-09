package io.github.astroryan.commerce.cafe24.http;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.FieldError;
import io.github.astroryan.commerce.http.ErrorDecoder;
import io.github.astroryan.commerce.http.HttpResult;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads Cafe24's error bodies: {@code {"error": {"code", "message", "more_info"}}} for one failure
 * and {@code {"errors": [...]}} when every item of a bulk call failed.
 *
 * <p>Cafe24 has no error code beyond the HTTP status ({@code code} repeats it), so the kind is the
 * kind of the status, with one exception: a 403 for an app that was deleted from the mall becomes
 * {@code REAUTHORIZATION_REQUIRED}. It can only be told from the other four meanings of 403 by its
 * message, which {@link #UNINSTALLED_MARKERS} holds.
 *
 * <p>A 207 (a bulk call that succeeded in part) is not a failure: the response body carries
 * {@code errors} next to the results.
 */
public final class Cafe24ErrorDecoder implements ErrorDecoder {

    /**
     * Parts of the message of the 403 that Cafe24 sends for an uninstalled app ("Uninstalled app.
     * Please re-acquire admin consent."), in lower case. Messages are localised, and only the
     * English one is documented.
     */
    static final List<String> UNINSTALLED_MARKERS = List.of("uninstalled app");

    /** A validation message names its field at the end: "... is a required field. (parameter.product_name)". */
    private static final Pattern FIELD = Pattern.compile("\\(parameter\\.([^)]+)\\)\\s*$");

    private final ObjectMapper mapper;

    public Cafe24ErrorDecoder(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public CommerceException decode(StoreRef store, HttpResult result) {
        if (result.status() < 400) {
            return null;
        }
        List<JsonNode> errors = errors(result);
        String message = errors.isEmpty() ? "" : errors.get(0).path("message").asText("");
        String code = errors.isEmpty() ? null : errors.get(0).path("code").asText(null);
        List<FieldError> fieldErrors = new ArrayList<>();
        for (JsonNode error : errors) {
            Matcher field = FIELD.matcher(error.path("message").asText(""));
            if (field.find()) {
                fieldErrors.add(new FieldError(field.group(1), error.path("message").asText(), error.path("code").asText(null)));
            }
        }
        ErrorKind kind = result.status() == 403 && isUninstalled(message)
            ? ErrorKind.REAUTHORIZATION_REQUIRED : ErrorKind.ofHttpStatus(result.status());
        return CommerceException
            .builder(kind, "Cafe24 answered HTTP " + result.status() + (message.isEmpty() ? "" : ": " + message))
            .store(store)
            .httpStatus(result.status())
            .platformCode(code)
            .requestId(result.header("X-Trace-ID"))
            .fieldErrors(fieldErrors)
            .rawBody(result.bodyText())
            .retryAfter(ErrorDecoder.retryAfter(result))
            .build();
    }

    private List<JsonNode> errors(HttpResult result) {
        List<JsonNode> errors = new ArrayList<>();
        try {
            JsonNode body = mapper.readTree(result.body());
            if (body.path("error").isObject()) {
                errors.add(body.get("error"));
            }
            body.path("errors").forEach(errors::add);
        } catch (IOException e) {
            // Not JSON (a gateway's page): the status decides alone
        }
        return errors;
    }

    private static boolean isUninstalled(String message) {
        String text = message.toLowerCase(Locale.ROOT);
        return UNINSTALLED_MARKERS.stream().anyMatch(text::contains);
    }
}
