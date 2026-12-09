package io.github.astroryan.commerce.shoplineglobal.adapter;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.api.Capabilities;
import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.FieldError;
import io.github.astroryan.commerce.error.UnsupportedCapabilityException;
import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.extension.PlatformExtension;
import io.github.astroryan.commerce.model.Money;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.ShoplineGlobalAdminApi;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/**
 * What every operation of the adapter goes through, for one store: the capability check, the extensions of a
 * request, the three failures an adapter raises itself, and the store's currency.
 */
final class ShoplineGlobalContext {

    static final Platform PLATFORM = Platform.SHOPLINE_GLOBAL;

    final StoreRef store;
    final ShoplineGlobalAdminApi api;
    final ObjectMapper mapper;
    final Capabilities capabilities = ShoplineGlobalCapabilities.TABLE;
    private final BiConsumer<Platform, Class<?>> ignored;
    private final Mono<String> currency;

    /**
     * @param ignored  receives every extension of another platform
     * @param currency the store's currency, read once per store and kept by the adapter
     */
    ShoplineGlobalContext(StoreRef store, ShoplineGlobalAdminApi api, ObjectMapper mapper,
                          BiConsumer<Platform, Class<?>> ignored, Mono<String> currency) {
        this.store = store;
        this.api = api;
        this.mapper = mapper;
        this.ignored = ignored;
        this.currency = currency;
    }

    /** The capability first: an unsupported operation fails before validation and before any request. */
    <T> Mono<T> mono(Capability capability, Supplier<Mono<T>> operation) {
        return Mono.defer(() -> capabilities.supports(capability) ? operation.get() : Mono.error(unsupported(capability)));
    }

    <T> Flux<T> flux(Capability capability, Supplier<Flux<T>> operation) {
        return Flux.defer(() -> capabilities.supports(capability) ? operation.get() : Flux.error(unsupported(capability)));
    }

    /**
     * The currency of the store. A product and a variant of SHOPLINE global carry prices without a currency,
     * so the first operation on them reads the store ({@code GET /merchants/shop.json}) before its own request.
     */
    Mono<String> currency() {
        return currency;
    }

    /** The extension of this platform on a request; every other one is reported as ignored. */
    <E extends PlatformExtension> Optional<E> select(Extensions<? super E> extensions, Class<E> type) {
        return extensions.select(PLATFORM, type, ignored);
    }

    /** For a request whose entity or scope has no extension class on this platform. */
    void reportIgnored(Extensions<?> extensions) {
        extensions.reportIgnored(PLATFORM, ignored);
    }

    private CommerceException unsupported(Capability capability) {
        return new UnsupportedCapabilityException(PLATFORM, capability,
            capability + " is not supported on SHOPLINE global: " + capabilities.describe(capability).note());
    }

    /** A value of an operation that SHOPLINE global cannot apply on its server, such as a filter. */
    CommerceException unsupported(Capability capability, String what) {
        return new UnsupportedCapabilityException(PLATFORM, capability, what);
    }

    /** A request that is refused before anything is sent. */
    CommerceException invalid(String field, String message) {
        return CommerceException.builder(ErrorKind.VALIDATION, field + ": " + message).store(store)
            .fieldErrors(List.of(new FieldError(field, message, null))).build();
    }

    CommerceException notFound(String what) {
        return CommerceException.builder(ErrorKind.NOT_FOUND, what + " does not exist").store(store).build();
    }

    /** A price SHOPLINE can take: one in the store's currency, because a price is sent without one. */
    void requireStoreCurrency(String field, Money money, String storeCurrency) {
        if (money != null && !money.currency().equals(storeCurrency)) {
            throw invalid(field, "the currency is " + money.currency() + ", but SHOPLINE global takes a price only in"
                + " the store's currency, " + storeCurrency);
        }
    }

    /** {@code get} of a missing resource completes empty; every other failure is passed on. */
    static <T> Mono<T> emptyWhenMissing(Mono<T> get) {
        return get.onErrorResume(CommerceException.class,
            failure -> failure.kind() == ErrorKind.NOT_FOUND ? Mono.empty() : Mono.error(failure));
    }
}
