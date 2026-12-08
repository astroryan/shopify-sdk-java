package io.github.astroryan.commerce;

import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.spi.CommerceAdapter;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The entry point of the unified API: holds one adapter per platform and gives the client of a
 * store, whatever its platform is.
 */
public final class Commerce {

    private final Map<Platform, CommerceAdapter> adapters;

    private Commerce(Map<Platform, CommerceAdapter> adapters) {
        this.adapters = adapters;
    }

    /** @throws IllegalArgumentException when two adapters are for the same platform */
    public static Commerce of(CommerceAdapter... adapters) {
        Map<Platform, CommerceAdapter> byPlatform = new EnumMap<>(Platform.class);
        for (CommerceAdapter adapter : adapters) {
            Platform platform = Objects.requireNonNull(adapter.platform(), "adapter.platform()");
            if (byPlatform.putIfAbsent(platform, adapter) != null) {
                throw new IllegalArgumentException("Two adapters are registered for " + platform);
            }
        }
        return new Commerce(byPlatform);
    }

    /** The platforms that have an adapter. */
    public Set<Platform> platforms() {
        return Collections.unmodifiableSet(adapters.keySet());
    }

    /** @throws IllegalArgumentException naming the registered platforms, when none is for {@code store.platform()} */
    public CommerceClient client(StoreRef store) {
        CommerceAdapter adapter = adapters.get(store.platform());
        if (adapter == null) {
            throw new IllegalArgumentException("No adapter is registered for " + store.platform()
                + "; registered: " + adapters.keySet());
        }
        return adapter.client(store);
    }
}
