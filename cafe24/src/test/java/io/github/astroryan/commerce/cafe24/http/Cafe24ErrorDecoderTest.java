package io.github.astroryan.commerce.cafe24.http;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.RateLimitedException;
import io.github.astroryan.commerce.error.ReauthorizationRequiredException;
import io.github.astroryan.commerce.error.ValidationException;
import io.github.astroryan.commerce.http.HttpResult;
import io.github.astroryan.commerce.json.CommerceJson;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Cafe24's error bodies, as the error-code page and the operations' own error examples show them. */
class Cafe24ErrorDecoderTest {

    private static final StoreRef MALL = StoreRef.of(Platform.CAFE24, "acmemall");

    private final Cafe24ErrorDecoder decoder = new Cafe24ErrorDecoder(CommerceJson.mapper());

    private CommerceException decode(int status, String body, Map<String, List<String>> headers) {
        return decoder.decode(MALL, new HttpResult(status, headers, body.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void successesAndPartialSuccessesAreNotFailures() {
        assertThat(decode(200, "{\"orders\":[]}", Map.of())).isNull();
        assertThat(decode(201, "{\"product\":{}}", Map.of())).isNull();
        assertThat(decode(207, "{\"shipments\":[],\"errors\":[{\"code\":422,\"message\":\"x\"}]}", Map.of())).isNull();
    }

    @Test
    void a403ForAnUninstalledAppIsReauthorizationRequired() {
        CommerceException failure = decode(403,
            "{\"error\":{\"code\":403,\"message\":\"Uninstalled app. Please re-acquire admin consent.\"}}", Map.of());

        assertThat(failure).isInstanceOf(ReauthorizationRequiredException.class);
        assertThat(failure.kind()).isEqualTo(ErrorKind.REAUTHORIZATION_REQUIRED);
        assertThat(failure.httpStatus()).isEqualTo(403);
        assertThat(failure.store()).isEqualTo(MALL);
    }

    @Test
    void theOtherMeaningsOf403ArePermission() {
        assertThat(decode(403, "{\"error\":{\"code\":403,\"message\":\"No authority to access.\"}}", Map.of()).kind())
            .isEqualTo(ErrorKind.PERMISSION);
        assertThat(decode(403, "<html>blocked</html>", Map.of()).kind()).isEqualTo(ErrorKind.PERMISSION);
    }

    @Test
    void aValidationErrorNamesItsField() {
        CommerceException failure = decode(422,
            "{\"error\":{\"code\":422,\"message\":\"Product name is a required field. (parameter.product_name)\"}}",
            Map.of("X-Trace-ID", List.of("trace-9")));

        assertThat(failure).isInstanceOf(ValidationException.class);
        assertThat(failure.getMessage()).contains("Product name is a required field");
        assertThat(failure.platformCode()).isEqualTo("422");
        assertThat(failure.requestId()).isEqualTo("trace-9");
        assertThat(failure.fieldErrors()).singleElement().satisfies(field -> assertThat(field.field()).isEqualTo("product_name"));
        assertThat(failure.rawBody()).contains("parameter.product_name");
    }

    @Test
    void aBulkCallThatFailedWhollyListsItsErrors() {
        CommerceException failure = decode(422, """
            {"errors":[{"code":"422","message":"Invalid order. (parameter.order_id)","more_info":{"order_id":"x"}},
                       {"code":"422","message":"The shipment does not exist."}]}""", Map.of());

        assertThat(failure.kind()).isEqualTo(ErrorKind.VALIDATION);
        assertThat(failure.platformCode()).isEqualTo("422");
        assertThat(failure.fieldErrors()).hasSize(1);
    }

    @Test
    void theStatusDecidesTheKind() {
        assertThat(decode(401, "{\"error\":{\"code\":401,\"message\":\"Authority to access is not valid.\"}}", Map.of()).kind())
            .isEqualTo(ErrorKind.AUTHENTICATION);
        assertThat(decode(404, "{\"error\":{\"code\":404,\"message\":\"Not found\"}}", Map.of()).kind()).isEqualTo(ErrorKind.NOT_FOUND);
        assertThat(decode(409, "{\"error\":{\"code\":409,\"message\":\"Resource already up to date\"}}", Map.of()).kind())
            .isEqualTo(ErrorKind.CONFLICT);
        assertThat(decode(503, "", Map.of()).kind()).isEqualTo(ErrorKind.SERVER);
    }

    @Test
    void a429CarriesTheWaitOfRetryAfter() {
        CommerceException failure = decode(429, "{\"error\":{\"code\":429,\"message\":\"Too much requests occur.\"}}",
            Map.of("Retry-After", List.of("3"), "X-Api-Call-Limit", List.of("40/40")));

        assertThat(failure).isInstanceOfSatisfying(RateLimitedException.class,
            limited -> assertThat(limited.retryAfter()).isEqualTo(Duration.ofSeconds(3)));
    }
}
