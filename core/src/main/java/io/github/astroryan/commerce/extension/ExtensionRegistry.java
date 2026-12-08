package io.github.astroryan.commerce.extension;

import io.github.astroryan.commerce.api.standin.Platform;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;

/** The extension classes declared by the platform modules on the classpath. */
final class ExtensionRegistry {

    private static final List<Class<? extends PlatformExtension>> ENTITY_TYPES = List.of(
            ProductExtension.class, VariantExtension.class, InventoryExtension.class, OrderExtension.class,
            OrderLineExtension.class, FulfillmentExtension.class, CustomerExtension.class,
            RequestScopeExtension.class);

    private ExtensionRegistry() {
    }

    /** The class a platform declared for an entity interface, or null. */
    static Class<? extends PlatformExtension> find(Platform platform, Class<?> entityType) {
        return Holder.TYPES.get(key(platform, entityType));
    }

    private static String key(Platform platform, Class<?> entityType) {
        return platform.key() + "/" + entityType.getName();
    }

    private static Map<String, Class<? extends PlatformExtension>> load() {
        Map<String, Class<? extends PlatformExtension>> types = new HashMap<>();
        for (ExtensionTypes declared : ServiceLoader.load(ExtensionTypes.class)) {
            for (Class<? extends PlatformExtension> type : declared.types()) {
                for (Class<? extends PlatformExtension> entityType : ENTITY_TYPES) {
                    if (!entityType.isAssignableFrom(type)) {
                        continue;
                    }
                    Class<?> previous = types.put(key(declared.platform(), entityType), type);
                    if (previous != null && previous != type) {
                        throw new IllegalStateException("Two " + entityType.getSimpleName() + " classes are declared for "
                                + declared.platform() + ": " + previous.getName() + " and " + type.getName());
                    }
                }
            }
        }
        return types;
    }

    private static final class Holder {
        static final Map<String, Class<? extends PlatformExtension>> TYPES = load();
    }
}
