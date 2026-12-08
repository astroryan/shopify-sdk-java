package io.github.astroryan.commerce.contract;

import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.FieldError;
import io.github.astroryan.commerce.error.UnsupportedCapabilityException;
import io.github.astroryan.commerce.error.ValidationException;
import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.extension.PlatformExtension;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.reactivestreams.Publisher;
import reactor.core.Exceptions;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/** What all contract classes share: the backend and the assertions for refused calls. */
public abstract class AbstractContract {

    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    /** Supplied by the platform module. */
    protected abstract ContractBackend backend();

    /** Stops what the backend started for the scenario, such as the server of {@link MockContractBackend}. */
    @AfterEach
    void closeBackend() throws Exception {
        if (backend() instanceof AutoCloseable closeable) {
            closeable.close();
        }
    }

    /** The result, or null when the {@code Mono} completes empty. */
    protected static <T> T await(Mono<T> mono) {
        return mono.block(TIMEOUT);
    }

    protected static <T> List<T> awaitAll(Flux<T> flux) {
        return flux.collectList().block(TIMEOUT);
    }

    /** The error a call ends with; fails when the call completes. */
    protected static Throwable failureOf(Publisher<?> call) {
        try {
            Flux.from(call).blockLast(TIMEOUT);
        } catch (RuntimeException e) {
            return Exceptions.unwrap(e);
        }
        throw new AssertionError("The call completed, but it was expected to fail");
    }

    /**
     * For an operation the platform does not support: asserts that the call fails with
     * {@code UnsupportedCapabilityException} and that nothing was sent, and returns true. Returns
     * false, without calling, when the operation is supported.
     */
    protected boolean refused(CommerceClient client, Capability capability, Supplier<? extends Publisher<?>> call) {
        if (client.capabilities().supports(capability)) {
            return false;
        }
        int sentBefore = backend().requestCount();
        Throwable failure = failureOf(call.get());
        assertThat(failure).as("%s is unsupported", capability).isInstanceOf(UnsupportedCapabilityException.class);
        assertThat(((CommerceException) failure).kind()).isEqualTo(ErrorKind.UNSUPPORTED);
        assertThat(((UnsupportedCapabilityException) failure).capability()).isEqualTo(capability.name());
        assertThat(((CommerceException) failure).platform()).isEqualTo(client.store().platform());
        assertThat(backend().requestCount()).as("requests sent for unsupported %s", capability).isEqualTo(sentBefore);
        return true;
    }

    /**
     * Asserts that a call without the required extension fails with {@code ValidationException},
     * with a field error that names the extension class, and that nothing was sent.
     */
    protected void assertMissingExtensionRefused(Class<? extends PlatformExtension> required,
                                                 Supplier<? extends Publisher<?>> call) {
        int sentBefore = backend().requestCount();
        Throwable failure = failureOf(call.get());
        assertThat(failure).isInstanceOf(ValidationException.class);
        assertThat(((ValidationException) failure).fieldErrors()).extracting(FieldError::field)
                .anyMatch(field -> field.startsWith(Extensions.fieldName(required, "")));
        assertThat(backend().requestCount()).as("requests sent for an invalid request").isEqualTo(sentBefore);
    }

    /** An entity that comes from a platform carries extensions of that platform only. */
    protected static void assertOwnPlatformOnly(CommerceClient client, Extensions<?> extensions) {
        assertThat(extensions.all()).allMatch(extension -> extension.platform() == client.store().platform());
    }

    /** Skips a scenario that writes when the backend does not allow writes. */
    protected void assumeWritesAllowed() {
        Assumptions.assumeTrue(backend().writesAllowed(), "writes are not allowed on this store");
    }
}
