package io.github.astroryan.commerce.error;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * The one exception type of the SDK. {@link #kind()} says what went wrong; four subclasses exist
 * for the cases a caller handles differently.
 */
public class CommerceException extends RuntimeException {

    private final Platform platform;
    private final StoreRef store;
    private final ErrorKind kind;
    private final int httpStatus;
    private final String platformCode;
    private final String requestId;
    private final List<FieldError> fieldErrors;
    private final String rawBody;
    private final String resourceId;

    protected CommerceException(Builder builder) {
        super(builder.message, builder.cause);
        this.platform = builder.platform;
        this.store = builder.store;
        this.kind = builder.kind;
        this.httpStatus = builder.httpStatus;
        this.platformCode = builder.platformCode;
        this.requestId = builder.requestId;
        this.fieldErrors = List.copyOf(builder.fieldErrors);
        this.rawBody = builder.rawBody;
        this.resourceId = builder.resourceId;
    }

    public static Builder builder(ErrorKind kind, String message) {
        return new Builder(kind, message);
    }

    /** Null when the failure belongs to no platform (a misuse of the core itself). */
    public Platform platform() {
        return platform;
    }

    /** Null when the failure belongs to no single store, for example in an OAuth callback. */
    public StoreRef store() {
        return store;
    }

    public ErrorKind kind() {
        return kind;
    }

    /** 0 when there was no response. */
    public int httpStatus() {
        return httpStatus;
    }

    /** The platform's error code as it was sent, or null. It is never mapped to an enum. */
    public String platformCode() {
        return platformCode;
    }

    /** The platform's request or trace ID, or null. */
    public String requestId() {
        return requestId;
    }

    public List<FieldError> fieldErrors() {
        return fieldErrors;
    }

    /** The response body as text, or null. */
    public String rawBody() {
        return rawBody;
    }

    /**
     * The platform's ID of a resource the failed operation did write, or null. Set for kind
     * {@code PARTIAL_WRITE}: the product that was created when a later step of the same operation
     * failed, so that the caller can read it instead of creating it again.
     */
    public String resourceId() {
        return resourceId;
    }

    /**
     * Collects the parts of a {@link CommerceException}. {@link #build()} returns the subclass that
     * belongs to the kind, so an {@code ErrorDecoder} only has to choose the kind.
     */
    public static final class Builder {

        private final ErrorKind kind;
        private String message;
        private Throwable cause;
        private Platform platform;
        private StoreRef store;
        private int httpStatus;
        private String platformCode;
        private String requestId;
        private List<FieldError> fieldErrors = List.of();
        private String rawBody;
        private String resourceId;
        private Duration retryAfter;

        private Builder(ErrorKind kind, String message) {
            this.kind = Objects.requireNonNull(kind, "kind");
            this.message = message;
        }

        /** Replaces the message, for a decoder that starts from {@code ErrorDecoder.fromStatus} and adds the platform's text. */
        public Builder message(String message) {
            this.message = message;
            return this;
        }

        public Builder cause(Throwable cause) {
            this.cause = cause;
            return this;
        }

        public Builder platform(Platform platform) {
            this.platform = platform;
            return this;
        }

        /** Sets the store and its platform. */
        public Builder store(StoreRef store) {
            this.store = store;
            if (store != null) {
                this.platform = store.platform();
            }
            return this;
        }

        public Builder httpStatus(int httpStatus) {
            this.httpStatus = httpStatus;
            return this;
        }

        public Builder platformCode(String platformCode) {
            this.platformCode = platformCode;
            return this;
        }

        public Builder requestId(String requestId) {
            this.requestId = requestId;
            return this;
        }

        public Builder fieldErrors(List<FieldError> fieldErrors) {
            this.fieldErrors = fieldErrors != null ? fieldErrors : List.of();
            return this;
        }

        public Builder rawBody(String rawBody) {
            this.rawBody = rawBody;
            return this;
        }

        /** The ID of a resource the operation wrote before it failed; for kind {@code PARTIAL_WRITE}. */
        public Builder resourceId(String resourceId) {
            this.resourceId = resourceId;
            return this;
        }

        /** The wait the platform asks for; only {@link RateLimitedException} keeps it. */
        public Builder retryAfter(Duration retryAfter) {
            this.retryAfter = retryAfter;
            return this;
        }

        public CommerceException build() {
            return switch (kind) {
                case REAUTHORIZATION_REQUIRED -> new ReauthorizationRequiredException(this);
                case RATE_LIMITED -> new RateLimitedException(this, retryAfter);
                case VALIDATION -> new ValidationException(this);
                default -> new CommerceException(this);
            };
        }
    }
}
