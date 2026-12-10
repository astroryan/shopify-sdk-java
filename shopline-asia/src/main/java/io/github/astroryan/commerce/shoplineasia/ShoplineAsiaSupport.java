package io.github.astroryan.commerce.shoplineasia;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.api.Capabilities;
import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.CapabilitySupport;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.FieldError;
import io.github.astroryan.commerce.error.UnsupportedCapabilityException;
import io.github.astroryan.commerce.model.Money;
import io.github.astroryan.commerce.shoplineasia.openapi.ShoplineAsiaOpenApi;
import io.github.astroryan.commerce.shoplineasia.openapi.model.Translatable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * What every operation of the adapter goes through, for one store: the capability check, the three
 * failures an adapter raises itself, and the conversions between the platform's translation
 * objects and time strings and the unified types.
 */
final class ShoplineAsiaSupport {

    /** The languages a translation object can hold: the properties of the generated {@code Translatable}. */
    static final Set<String> LANGUAGES = Arrays.stream(Translatable.class.getDeclaredFields())
        .map(field -> field.getAnnotation(JsonProperty.class))
        .filter(Objects::nonNull)
        .map(JsonProperty::value)
        .collect(Collectors.toCollection(TreeSet::new));

    private static final TypeReference<LinkedHashMap<String, String>> TEXT = new TypeReference<>() { };

    final StoreRef store;
    final ShoplineAsiaOpenApi api;
    final ObjectMapper mapper;
    final BiConsumer<Platform, Class<?>> ignored;
    final Capabilities capabilities;
    private final Mono<ShoplineAsiaStoreFacts> facts;

    ShoplineAsiaSupport(StoreRef store, ShoplineAsiaOpenApi api, ObjectMapper mapper, BiConsumer<Platform, Class<?>> ignored,
                        Capabilities capabilities, Mono<ShoplineAsiaStoreFacts> facts) {
        this.store = store;
        this.api = api;
        this.mapper = mapper;
        this.ignored = ignored;
        this.capabilities = capabilities;
        this.facts = facts;
    }

    /** The default language and the currency of the store: one request for the first caller, none after it. */
    Mono<ShoplineAsiaStoreFacts> facts() {
        return facts;
    }

    // --- the order of every operation: capability, then validation, then the request ---

    /** Refuses an unsupported operation; otherwise runs the body, whose validation failures become the error. */
    <T> Mono<T> call(Capability capability, Supplier<Mono<T>> body) {
        return Mono.defer(() -> {
            CapabilitySupport support = capabilities.describe(capability);
            return support.supported() ? body.get() : Mono.error(unsupported(capability, support.note()));
        });
    }

    <T> Flux<T> callMany(Capability capability, Supplier<Flux<T>> body) {
        return Flux.defer(() -> {
            CapabilitySupport support = capabilities.describe(capability);
            return support.supported() ? body.get() : Flux.error(unsupported(capability, support.note()));
        });
    }

    CommerceException unsupported(Capability capability, String what) {
        return new UnsupportedCapabilityException(Platform.SHOPLINE_ASIA, capability,
            capability + " on SHOPLINE Asia: " + what);
    }

    CommerceException invalid(String field, String message) {
        return CommerceException.builder(ErrorKind.VALIDATION, field + ": " + message).store(store)
            .fieldErrors(List.of(new FieldError(field, message, null))).build();
    }

    CommerceException notFound(String what) {
        return CommerceException.builder(ErrorKind.NOT_FOUND, what + " does not exist").store(store).build();
    }

    /** For {@code get}: a resource the platform does not have is no result, not a failure. */
    static <T> Mono<T> emptyWhenMissing(Mono<T> read) {
        return read.onErrorResume(CommerceException.class,
            failure -> failure.kind() == ErrorKind.NOT_FOUND ? Mono.empty() : Mono.error(failure));
    }

    // --- text ---

    /** Every language of a translation object; null when the platform sent none. */
    Map<String, String> translations(Translatable text) {
        return text == null ? null : mapper.convertValue(text, TEXT);
    }

    /** The text in one language; null when there is none. */
    String text(Translatable text, String language) {
        return text == null || language == null ? null : translations(text).get(language);
    }

    /** For a request, before anything is sent: a language the platform cannot store is not dropped silently. */
    void checkLanguages(String field, Map<String, String> translations) {
        if (translations != null && !LANGUAGES.containsAll(translations.keySet())) {
            throw invalid(field, "SHOPLINE Asia stores text in " + LANGUAGES + " only, not in " + translations.keySet());
        }
    }

    /**
     * The translation object to send: the extension's languages, and the unified text for the
     * store's default language. Null when neither is set, so that the field is not sent.
     */
    Translatable translatable(String field, String defaultLanguage, String text, Map<String, String> translations) {
        Map<String, String> all = new LinkedHashMap<>();
        if (translations != null) {
            translations.forEach((language, value) -> {
                if (value != null) {
                    all.put(language, value);
                }
            });
        }
        if (text != null) {
            if (defaultLanguage == null || !LANGUAGES.contains(defaultLanguage)) {
                throw invalid(field, "the store's default language '" + defaultLanguage + "' is not one the Open API "
                    + "writes (" + LANGUAGES + "); send the text in the extension's translations");
            }
            all.put(defaultLanguage, text);
        }
        return all.isEmpty() ? null : mapper.convertValue(all, Translatable.class);
    }

    // --- values ---

    /**
     * A time as the platform writes it ({@code 2019-09-26T09:56:16.803+00:00}, in webhooks
     * {@code 2023-12-18T08:41:00.956Z}). Text that is no such time reads as null: one odd field
     * must not fail the whole entity.
     */
    static Instant instant(String time) {
        if (time == null || time.isBlank()) {
            return null;
        }
        try {
            return OffsetDateTime.parse(time).toInstant();
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** A write takes a plain number in the store's currency, so an amount in another currency is refused. */
    void checkCurrency(String field, Money money, ShoplineAsiaStoreFacts facts) {
        if (money != null && facts.currency() != null && !facts.currency().equals(money.currency())) {
            throw invalid(field, "the store's currency is " + facts.currency() + ", not " + money.currency());
        }
    }

    /**
     * A generated enum as the platform wrote it; null for a value this version of the SDK does not
     * know, which the generated enum cannot keep. Only for an enum inside a list: a single enum
     * member of a generated model has a {@code get…Raw()} that keeps the unknown value too.
     */
    static String raw(Enum<?> constant) {
        // The generated enums print the platform's value, and "null" for UNKNOWN_TO_SDK
        return constant == null || "null".equals(constant.toString()) ? null : constant.toString();
    }

    static Integer whole(Number number) {
        return number == null ? null : number.intValue();
    }
}
