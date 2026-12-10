package io.github.astroryan.commerce.http;

import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.auth.AccessTokenProvider;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.observe.CallEvent;
import io.github.astroryan.commerce.observe.CommerceListener;
import io.github.astroryan.commerce.observe.RetryEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.time.Duration;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Runs every native call of one platform API through the same steps:
 * <ol>
 *   <li>take the store's token and add credentials and fixed headers ({@link RequestAuthorizer});</li>
 *   <li>wait for a permit of the store's {@link Throttle};</li>
 *   <li>send ({@link HttpTransport});</li>
 *   <li>turn a failed response into an exception ({@link ErrorDecoder});</li>
 *   <li>decide whether to send again ({@link RetryPolicy}).</li>
 * </ol>
 * A response with HTTP 401 causes one token refresh and one more send: a 401 means the request
 * was not processed, so this is safe for writes too. A connection failure or a timeout becomes
 * a {@link CommerceException} of kind {@code TRANSPORT}; only the {@link RetryPolicy} decides whether
 * it is sent again. A 3xx response fails the call with kind {@code TRANSPORT} and its status: no
 * redirect is followed, so the store's credentials reach no other address.
 *
 * <p>The throttles of the stores are kept as long as the executor lives, one small object per store
 * that was ever called through it.
 */
public final class ApiCallExecutor {

    private static final Logger log = LoggerFactory.getLogger(ApiCallExecutor.class);

    private final HttpTransport transport;
    private final RequestAuthorizer authorizer;
    private final Function<StoreRef, Throttle> throttleFactory;
    private final ErrorDecoder errorDecoder;
    private final RetryPolicy retryPolicy;
    private final AccessTokenProvider tokens;
    private final List<CommerceListener> listeners;
    // Lower case
    private final Set<String> diagnosticHeaders;
    private final Map<StoreRef, Throttle> throttles = new ConcurrentHashMap<>();

    private ApiCallExecutor(Builder builder) {
        this.transport = Objects.requireNonNull(builder.transport, "transport");
        this.authorizer = Objects.requireNonNull(builder.authorizer, "authorizer");
        this.throttleFactory = builder.throttleFactory;
        this.errorDecoder = builder.errorDecoder;
        this.retryPolicy = builder.retryPolicy;
        this.tokens = builder.tokens;
        this.listeners = List.copyOf(builder.listeners);
        this.diagnosticHeaders = Set.copyOf(builder.diagnosticHeaders);
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * @param operation the name of the call for listeners and logs
     * @param safety    whether the call may be sent again after an HTTP 5xx
     * @return the successful response. It fails with a {@link CommerceException}.
     */
    public Mono<HttpResult> execute(StoreRef store, String operation, HttpCall call, ReplaySafety safety) {
        return Mono.defer(() -> attempt(new Attempt(store, operation, call, safety), 0, null));
    }

    private record Attempt(StoreRef store, String operation, HttpCall call, ReplaySafety safety) {
    }

    /**
     * @param retries   how often the retry policy has had the call sent again
     * @param refreshed the token that replaced one rejected with 401; null before such a refresh
     */
    private Mono<HttpResult> attempt(Attempt attempt, int retries, StoreToken refreshed) {
        StoreRef store = attempt.store();
        Mono<Optional<StoreToken>> token = tokens == null ? Mono.just(Optional.empty())
            : (refreshed != null ? Mono.just(refreshed) : tokens.token(store)).map(Optional::of);

        return token.flatMap(current -> {
            HttpCall authorized = authorizer.authorize(attempt.call(), current.orElse(null));
            Throttle throttle = throttles.computeIfAbsent(store, throttleFactory);
            // The number of this send, counting the one after a token refresh
            int sendNumber = retries + (refreshed != null ? 2 : 1);

            // A failure of the throttle itself is outside the resume below: it goes to the caller
            return throttle.acquire(authorized).then(Mono.defer(() -> send(attempt, authorized, throttle, sendNumber)
                .onErrorResume(CommerceException.class, failure -> {
                    if (failure.httpStatus() == 401 && current.isPresent() && refreshed == null) {
                        log.debug("{} {}: HTTP 401, refreshing the token", store, attempt.operation());
                        return tokens.refreshRejected(store, current.get())
                            .flatMap(fresh -> attempt(attempt, retries, fresh));
                    }
                    Optional<Duration> wait = retryPolicy.retryDelay(failure, attempt.safety(), retries);
                    if (wait.isEmpty()) {
                        return Mono.error(failure);
                    }
                    log.debug("{} {}: {} (HTTP {}), sending again in {}", store, attempt.operation(),
                        failure.kind(), failure.httpStatus(), wait.get());
                    CommerceListener.each(listeners, listener -> listener.onRetry(
                        new RetryEvent(store, attempt.operation(), retries + 1, failure.kind(), wait.get())));
                    // A token refreshed after a 401 is kept, so a call refreshes at most once
                    return Mono.delay(wait.get()).then(Mono.defer(() -> attempt(attempt, retries + 1, refreshed)));
                })));
        });
    }

    private Mono<HttpResult> send(Attempt attempt, HttpCall authorized, Throttle throttle, int sendNumber) {
        StoreRef store = attempt.store();
        long start = System.nanoTime();
        return transport.exchange(authorized)
            .onErrorMap(error -> !(error instanceof CommerceException), error -> CommerceException
                .builder(ErrorKind.TRANSPORT, "No response from " + authorized.uri().getHost() + ": " + error)
                .store(store)
                .cause(error)
                .build())
            .doOnError(error -> report(attempt, sendNumber, 0, start, Map.of()))
            .flatMap(result -> {
                throttle.update(result);
                report(attempt, sendNumber, result.status(), start, result.headers());
                if (result.status() >= 300 && result.status() < 400) {
                    return Mono.error(redirectRefused(store, authorized, result));
                }
                CommerceException failure = errorDecoder.decode(store, result);
                return failure == null ? Mono.just(result) : Mono.error(failure);
            });
    }

    // A redirect is never followed: the request carries the store's credentials, and a 307 or 308
    // would send them, the method and the body to wherever the answer points
    private static CommerceException redirectRefused(StoreRef store, HttpCall call, HttpResult result) {
        return CommerceException
            .builder(ErrorKind.TRANSPORT, "HTTP " + result.status() + ": " + call.uri().getHost()
                + " answered with a redirect to " + redirectTarget(result.header("Location"))
                + ", which is not followed; no request was sent there")
            .store(store)
            .httpStatus(result.status())
            .build();
    }

    // The scheme and host of the target only: its path and query can hold what the platform put there
    private static String redirectTarget(String location) {
        if (location == null) {
            return "an unnamed address";
        }
        try {
            URI target = URI.create(location.trim());
            return target.getHost() == null ? "a path of the same host" : target.getScheme() + "://" + target.getHost();
        } catch (IllegalArgumentException e) {
            return "an unreadable address";
        }
    }

    private void report(Attempt attempt, int sendNumber, int status, long startNanos,
                        Map<String, List<String>> responseHeaders) {
        Duration duration = Duration.ofNanos(System.nanoTime() - startNanos);
        log.debug("{} {}: send {} answered with HTTP {} after {} ms", attempt.store(), attempt.operation(),
            sendNumber, status, duration.toMillis());
        // Listeners get the allowlisted headers only: a response can carry Set-Cookie or a token
        Map<String, List<String>> visible = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        responseHeaders.forEach((name, values) -> {
            if (diagnosticHeaders.contains(name.toLowerCase(Locale.ROOT))) {
                visible.put(name, List.copyOf(values));
            }
        });
        CommerceListener.each(listeners, listener -> listener.onCall(new CallEvent(attempt.store(), attempt.operation(),
            sendNumber, status, duration, Collections.unmodifiableMap(visible))));
    }

    public static final class Builder {

        private HttpTransport transport;
        private RequestAuthorizer authorizer;
        private Function<StoreRef, Throttle> throttleFactory = store -> Throttle.NONE;
        private ErrorDecoder errorDecoder = ErrorDecoder.BY_STATUS;
        private RetryPolicy retryPolicy = RetryPolicy.STANDARD;
        private AccessTokenProvider tokens;
        private List<CommerceListener> listeners = List.of();
        private final Set<String> diagnosticHeaders = new HashSet<>(CallEvent.DIAGNOSTIC_HEADERS);

        private Builder() {
        }

        /**
         * Response headers of this platform API that listeners may see, in addition to
         * {@link CallEvent#DIAGNOSTIC_HEADERS}. Name only headers that never hold a credential.
         */
        public Builder diagnosticHeaders(String... names) {
            for (String name : names) {
                diagnosticHeaders.add(name.toLowerCase(Locale.ROOT));
            }
            return this;
        }

        public Builder transport(HttpTransport transport) {
            this.transport = transport;
            return this;
        }

        public Builder authorizer(RequestAuthorizer authorizer) {
            this.authorizer = authorizer;
            return this;
        }

        /** Makes the throttle of a store; called once per store. Without it nothing is throttled. */
        public Builder throttle(Function<StoreRef, Throttle> throttleFactory) {
            this.throttleFactory = Objects.requireNonNull(throttleFactory, "throttleFactory");
            return this;
        }

        /** Without it a response fails by its HTTP status alone. */
        public Builder errorDecoder(ErrorDecoder errorDecoder) {
            this.errorDecoder = Objects.requireNonNull(errorDecoder, "errorDecoder");
            return this;
        }

        /** Without it {@link RetryPolicy#STANDARD} applies. */
        public Builder retryPolicy(RetryPolicy retryPolicy) {
            this.retryPolicy = Objects.requireNonNull(retryPolicy, "retryPolicy");
            return this;
        }

        /**
         * Where the tokens come from. Without it the authorizer gets no token and must hold the
         * credentials itself, and an HTTP 401 goes to the caller.
         */
        public Builder tokens(AccessTokenProvider tokens) {
            this.tokens = tokens;
            return this;
        }

        public Builder listeners(List<CommerceListener> listeners) {
            this.listeners = Objects.requireNonNull(listeners, "listeners");
            return this;
        }

        public ApiCallExecutor build() {
            return new ApiCallExecutor(this);
        }
    }
}
