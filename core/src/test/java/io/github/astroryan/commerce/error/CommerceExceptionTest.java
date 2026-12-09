package io.github.astroryan.commerce.error;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CommerceExceptionTest {

    private static final StoreRef STORE = StoreRef.of(Platform.CAFE24, "acmemall");

    @Test
    @DisplayName("Should carry what the platform sent, unmapped")
    void carriesAllParts() {
        Throwable cause = new IllegalStateException("cause");
        CommerceException error = CommerceException.builder(ErrorKind.CONFLICT, "Already exists")
            .store(STORE).httpStatus(409).platformCode("42201").requestId("trace-1")
            .rawBody("{\"error\":{\"code\":42201}}").cause(cause).build();

        assertThat(error).hasMessage("Already exists").hasCause(cause);
        assertThat(error.getClass()).isEqualTo(CommerceException.class);
        assertThat(error.platform()).isEqualTo(Platform.CAFE24);
        assertThat(error.store()).isEqualTo(STORE);
        assertThat(error.kind()).isEqualTo(ErrorKind.CONFLICT);
        assertThat(error.httpStatus()).isEqualTo(409);
        assertThat(error.platformCode()).isEqualTo("42201");
        assertThat(error.requestId()).isEqualTo("trace-1");
        assertThat(error.rawBody()).isEqualTo("{\"error\":{\"code\":42201}}");
        assertThat(error.fieldErrors()).isEmpty();
    }

    @Test
    @DisplayName("Should build the subclass that belongs to the kind")
    void buildsSubclassOfKind() {
        CommerceException validation = CommerceException.builder(ErrorKind.VALIDATION, "Invalid")
            .platform(Platform.SHOPIFY)
            .fieldErrors(List.of(new FieldError("title", "Title can't be blank", "BLANK"))).build();
        assertThat(validation).isInstanceOf(ValidationException.class);
        assertThat(validation.fieldErrors()).containsExactly(new FieldError("title", "Title can't be blank", "BLANK"));
        assertThat(validation.store()).isNull();
        assertThat(validation.httpStatus()).isZero();

        CommerceException limited = CommerceException.builder(ErrorKind.RATE_LIMITED, "Slow down")
            .retryAfter(Duration.ofSeconds(2)).build();
        assertThat(limited).isInstanceOf(RateLimitedException.class);
        assertThat(((RateLimitedException) limited).retryAfter()).isEqualTo(Duration.ofSeconds(2));

        assertThat(CommerceException.builder(ErrorKind.REAUTHORIZATION_REQUIRED, "Authorize again").build())
            .isInstanceOf(ReauthorizationRequiredException.class);
    }

    @Test
    @DisplayName("Should let a decoder replace the message after the builder was made from the status")
    void messageCanBeReplaced() {
        CommerceException.Builder fromStatus = CommerceException.builder(ErrorKind.NOT_FOUND, "HTTP 404")
            .store(STORE).httpStatus(404);

        CommerceException error = fromStatus.message("HTTP 404: No such product").platformCode("404").build();

        assertThat(error).hasMessage("HTTP 404: No such product");
        assertThat(error.kind()).isEqualTo(ErrorKind.NOT_FOUND);
        assertThat(error.httpStatus()).isEqualTo(404);
        assertThat(error.store()).isEqualTo(STORE);
    }

    @Test
    @DisplayName("Should name the capability and the platform of an unsupported operation")
    void unsupportedCapability() {
        UnsupportedCapabilityException error = new UnsupportedCapabilityException(Platform.CAFE24, "WEBHOOK_SUBSCRIBE",
            "Cafe24 has no API for webhook subscriptions; configure them in the developer center");

        assertThat(error.kind()).isEqualTo(ErrorKind.UNSUPPORTED);
        assertThat(error.capability()).isEqualTo("WEBHOOK_SUBSCRIBE");
        assertThat(error.platform()).isEqualTo(Platform.CAFE24);
        assertThat(new WebhookVerificationException(Platform.SHOPIFY, "The signature does not match").kind())
            .isEqualTo(ErrorKind.AUTHENTICATION);
    }

    @Test
    @DisplayName("Should map an HTTP status to a kind; 402 and 423 mean the store is unavailable")
    void kindOfHttpStatus() {
        assertThat(ErrorKind.ofHttpStatus(401)).isEqualTo(ErrorKind.AUTHENTICATION);
        assertThat(ErrorKind.ofHttpStatus(402)).isEqualTo(ErrorKind.STORE_UNAVAILABLE);
        assertThat(ErrorKind.ofHttpStatus(403)).isEqualTo(ErrorKind.PERMISSION);
        assertThat(ErrorKind.ofHttpStatus(404)).isEqualTo(ErrorKind.NOT_FOUND);
        assertThat(ErrorKind.ofHttpStatus(409)).isEqualTo(ErrorKind.CONFLICT);
        assertThat(ErrorKind.ofHttpStatus(422)).isEqualTo(ErrorKind.VALIDATION);
        assertThat(ErrorKind.ofHttpStatus(423)).isEqualTo(ErrorKind.STORE_UNAVAILABLE);
        assertThat(ErrorKind.ofHttpStatus(429)).isEqualTo(ErrorKind.RATE_LIMITED);
        assertThat(ErrorKind.ofHttpStatus(500)).isEqualTo(ErrorKind.SERVER);
        assertThat(ErrorKind.ofHttpStatus(503)).isEqualTo(ErrorKind.SERVER);
    }

    @Test
    @DisplayName("Should give each platform its configuration key and reject a store without an ID")
    void platformAndStore() {
        assertThat(Platform.SHOPIFY.key()).isEqualTo("shopify");
        assertThat(Platform.SHOPLINE_GLOBAL.key()).isEqualTo("shopline-global");
        assertThat(Platform.SHOPLINE_ASIA.key()).isEqualTo("shopline-asia");
        assertThat(Platform.CAFE24.key()).isEqualTo("cafe24");

        assertThat(StoreRef.of(Platform.CAFE24, "acmemall")).isEqualTo(new StoreRef(Platform.CAFE24, "acmemall"));
        assertThat(StoreRef.of(Platform.SHOPLINE_GLOBAL, "acme")).isNotEqualTo(StoreRef.of(Platform.SHOPLINE_ASIA, "acme"));
        assertThatThrownBy(() -> StoreRef.of(Platform.CAFE24, " ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> StoreRef.of(null, "acme")).isInstanceOf(NullPointerException.class);
    }
}
