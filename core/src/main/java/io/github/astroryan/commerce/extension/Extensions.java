package io.github.astroryan.commerce.extension;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.model.DiagnosticText;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiConsumer;

/**
 * The extensions of one unified entity or request: at most one per platform. Immutable.
 *
 * <p>In the SDK's JSON form it is an object keyed by platform, for example
 * {@code {"cafe24": {"supplyPrice": "21000.00"}}}.
 *
 * @param <X> the entity interface, for example {@link ProductExtension}
 */
@JsonSerialize(using = ExtensionsSerializer.class)
@JsonDeserialize(using = ExtensionsDeserializer.class)
public final class Extensions<X extends PlatformExtension> {

    private static final Extensions<?> NONE = new Extensions<>(Map.of());

    private final Map<Platform, X> byPlatform;

    private Extensions(Map<Platform, X> byPlatform) {
        this.byPlatform = byPlatform;
    }

    @SuppressWarnings("unchecked")
    public static <X extends PlatformExtension> Extensions<X> none() {
        return (Extensions<X>) NONE;
    }

    /** @throws IllegalArgumentException when two extensions belong to the same platform */
    public static <X extends PlatformExtension> Extensions<X> of(Collection<? extends X> extensions) {
        Extensions<X> result = none();
        for (X extension : extensions) {
            result = result.with(extension);
        }
        return result;
    }

    /**
     * A copy with one more extension.
     *
     * @throws IllegalArgumentException when this already holds an extension of the same platform
     */
    public Extensions<X> with(X extension) {
        Objects.requireNonNull(extension, "extension");
        Platform platform = Objects.requireNonNull(extension.platform(), "extension.platform()");
        X present = byPlatform.get(platform);
        if (present != null) {
            throw new IllegalArgumentException("Two extensions of " + platform + " on one object: "
                    + present.getClass().getSimpleName() + " and " + extension.getClass().getSimpleName());
        }
        Map<Platform, X> copy = new EnumMap<>(Platform.class);
        copy.putAll(byPlatform);
        copy.put(platform, extension);
        return new Extensions<>(Collections.unmodifiableMap(copy));
    }

    /** The extension of the given class; empty when this holds none, as for an entity of another platform. */
    public <E extends PlatformExtension> Optional<E> get(Class<E> type) {
        return byPlatform.values().stream().filter(type::isInstance).map(type::cast).findFirst();
    }

    /**
     * For an adapter: the extension its platform reads from a request. Every extension of another
     * platform is ignored and reported to {@code ignored} with the target platform and the class of
     * the extension, which are the arguments of {@code CommerceListener.onExtensionIgnored}.
     *
     * @param target the adapter's platform
     * @param type the extension class of the target platform for this entity
     * @throws IllegalArgumentException when the extension of the target platform is not of that class
     */
    public <E extends PlatformExtension> Optional<E> select(Platform target, Class<E> type,
                                                            BiConsumer<Platform, Class<?>> ignored) {
        reportIgnored(target, ignored);
        X own = byPlatform.get(target);
        if (own != null && !type.isInstance(own)) {
            throw new IllegalArgumentException("The extension of " + target + " must be a " + type.getSimpleName()
                    + " but is a " + own.getClass().getSimpleName());
        }
        return Optional.ofNullable(type.cast(own));
    }

    /**
     * For an adapter whose platform has no extension for this entity: reports every extension of
     * another platform to {@code ignored}, as {@link #select} does.
     */
    public void reportIgnored(Platform target, BiConsumer<Platform, Class<?>> ignored) {
        for (X extension : byPlatform.values()) {
            if (extension.platform() != target) {
                ignored.accept(target, extension.getClass());
            }
        }
    }

    /** All extensions, in the order of the platform enum. */
    public Collection<X> all() {
        return byPlatform.values();
    }

    public boolean isEmpty() {
        return byPlatform.isEmpty();
    }

    /**
     * The name of an extension field in a field error: the simple class name, a dot and the field,
     * for example {@code Cafe24Product.supplyPrice}. Every adapter uses this form.
     */
    public static String fieldName(Class<? extends PlatformExtension> type, String field) {
        return type.getSimpleName() + "." + field;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Extensions<?> that && byPlatform.equals(that.byPlatform);
    }

    @Override
    public int hashCode() {
        return byPlatform.hashCode();
    }

    /** The extensions by platform, with the addresses in their text cut down to scheme, host and path. */
    @Override
    public String toString() {
        return DiagnosticText.withoutUrlSecrets(byPlatform.toString());
    }
}
