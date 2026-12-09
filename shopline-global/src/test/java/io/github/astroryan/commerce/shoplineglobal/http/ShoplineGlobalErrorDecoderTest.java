package io.github.astroryan.commerce.shoplineglobal.http;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.RateLimitedException;
import io.github.astroryan.commerce.http.HttpResult;
import io.github.astroryan.commerce.json.CommerceJson;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Bodies are the examples of SHOPLINE's documentation; none was recorded from a real store. */
class ShoplineGlobalErrorDecoderTest {

    private static final StoreRef STORE = StoreRef.of(Platform.SHOPLINE_GLOBAL, "acme");

    private final ShoplineGlobalErrorDecoder rest = ShoplineGlobalErrorDecoder.rest(CommerceJson.mapper());
    private final ShoplineGlobalErrorDecoder graphQl = ShoplineGlobalErrorDecoder.graphQl(CommerceJson.mapper());

    private static HttpResult result(int status, String body) {
        return new HttpResult(status, Map.of("TraceId", List.of("trace-7")), body.getBytes(StandardCharsets.UTF_8));
    }

    @ParameterizedTest
    @CsvSource({
        "400, VALIDATION", "401, AUTHENTICATION", "402, STORE_UNAVAILABLE", "403, PERMISSION", "404, NOT_FOUND",
        "405, UNSUPPORTED", "422, VALIDATION", "423, STORE_UNAVAILABLE", "429, RATE_LIMITED",
        "433, STORE_UNAVAILABLE", "434, STORE_UNAVAILABLE", "435, STORE_UNAVAILABLE", "436, STORE_UNAVAILABLE",
        "500, SERVER", "501, UNSUPPORTED", "503, SERVER", "504, SERVER"})
    void theStatusDecidesTheKind(int status, ErrorKind kind) {
        CommerceException failure = rest.decode(STORE, result(status, "{\"errors\":\"Store has been frozen or closed\"}"));

        assertThat(failure.kind()).isEqualTo(kind);
        assertThat(failure.httpStatus()).isEqualTo(status);
        assertThat(failure.getMessage()).isEqualTo("HTTP " + status + ": Store has been frozen or closed");
        assertThat(failure.requestId()).isEqualTo("trace-7");
        assertThat(failure.rawBody()).contains("frozen");
        assertThat(failure.store()).isEqualTo(STORE);
    }

    @Test
    void aThrottledResponseHasNoWaitBecauseShoplineSendsNone() {
        CommerceException failure = rest.decode(STORE, result(429, "{\"errors\":\"Too many request\"}"));

        assertThat(failure).isInstanceOfSatisfying(RateLimitedException.class, e -> assertThat(e.retryAfter()).isNull());
    }

    @Test
    void aBodyThatIsNotTheDocumentedShapeStillFailsByItsStatus() {
        assertThat(rest.decode(STORE, result(502, "<html>Bad Gateway</html>")).kind()).isEqualTo(ErrorKind.SERVER);
        assertThat(rest.decode(STORE, result(422, "{\"errors\":{\"title\":[\"is required\"]}}")).getMessage())
            .isEqualTo("HTTP 422: {\"title\":[\"is required\"]}");
        assertThat(rest.decode(STORE, result(404, "")).getMessage()).isEqualTo("HTTP 404");
    }

    @Test
    void aSuccessIsNoFailureAndRestNeverReadsA200Body() {
        assertThat(rest.decode(STORE, result(200, "{\"errors\":[{\"message\":\"ignored for REST\"}]}"))).isNull();
        assertThat(graphQl.decode(STORE, result(200, "{\"data\":{\"shop\":{\"id\":\"1\"}}}"))).isNull();
    }

    @ParameterizedTest
    @CsvSource({
        "TOO_MANY_REQUESTS, RATE_LIMITED", "REQUEST_LIMIT_EXCEEDED, RATE_LIMITED", "DATA_NOT_EXIST, NOT_FOUND",
        "PARAM_ILLEGAL, VALIDATION", "SYSTEM_ERROR, SERVER", "REMOTE_ERROR, SERVER", "INNER_FAIL, SERVER",
        "A_CODE_OF_THE_FUTURE, VALIDATION"})
    void aGraphQlCodeInA200ResponseDecidesTheKind(String code, ErrorKind kind) {
        CommerceException failure = graphQl.decode(STORE, result(200,
            "{\"errors\":[{\"message\":\"" + code + "\",\"extensions\":{\"code\":\"" + code + "\"}}],\"data\":{\"api\":null}}"));

        assertThat(failure.kind()).isEqualTo(kind);
        assertThat(failure.platformCode()).isEqualTo(code);
        assertThat(failure.httpStatus()).isEqualTo(200);
        assertThat(failure.requestId()).isEqualTo("trace-7");
    }

    @Test
    void aGraphQlErrorWithoutCodeIsAFaultOfTheDocument() {
        CommerceException failure = graphQl.decode(STORE, result(200, "{\"errors\":[{\"message\":"
            + "\"maximum query depth exceeded 14 > 13\",\"extensions\":{\"classification\":\"ExecutionAborted\"}}]}"));

        assertThat(failure.kind()).isEqualTo(ErrorKind.VALIDATION);
        assertThat(failure.platformCode()).isNull();
        assertThat(failure.getMessage()).isEqualTo("maximum query depth exceeded 14 > 13");
    }

    @Test
    void graphQlFailsByStatusLikeRest() {
        CommerceException failure = graphQl.decode(STORE, result(402, "{\"errors\":\"Store has been frozen or closed\"}"));

        assertThat(failure.kind()).isEqualTo(ErrorKind.STORE_UNAVAILABLE);
    }

    @ParameterizedTest
    @CsvSource({
        "REQUEST_FREQUENTLY, RATE_LIMITED", "OAUTH_CODE_INVALID, REAUTHORIZATION_REQUIRED",
        "STORE_NOT_INSTALL_APP, REAUTHORIZATION_REQUIRED", "APP_AUDIT_NOT_PASS, REAUTHORIZATION_REQUIRED",
        "STORE_INFORMATION_ERROR, STORE_UNAVAILABLE", "REQUEST_NOT_IN_APP_IP_WHITELIST, PERMISSION",
        "TOKEN_CREATE_EXCEPTION, SERVER"})
    void aTokenEndpointFailureIsReadFromItsEnvelope(String code, ErrorKind kind) throws Exception {
        HttpResult result = result(200, "{\"code\":500,\"i18nCode\":\"" + code + "\",\"message\":\"why\",\"data\":null,\"traceId\":\"trace-token\"}");

        CommerceException failure = ShoplineGlobalErrorDecoder.tokenFailure(STORE, result, CommerceJson.mapper().readTree(result.body()));

        assertThat(failure.kind()).isEqualTo(kind);
        assertThat(failure.platformCode()).isEqualTo(code);
        assertThat(failure.requestId()).isEqualTo("trace-token");
        assertThat(failure.getMessage()).contains(code).contains("why");
    }
}
