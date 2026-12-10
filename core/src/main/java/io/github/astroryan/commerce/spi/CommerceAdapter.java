package io.github.astroryan.commerce.spi;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.api.CommerceClient;

/**
 * One platform's implementation of the unified API. The entry class of a platform module returns
 * it ({@code cafe24.adapter()}), and {@code Commerce.of(...)} collects the adapters of an application.
 */
public interface CommerceAdapter {

    Platform platform();

    /**
     * The unified client of one store. It sends nothing: a store without a token fails at the
     * first call.
     *
     * @param store a store of {@link #platform()}
     */
    CommerceClient client(StoreRef store);
}
