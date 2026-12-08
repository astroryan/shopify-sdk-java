package io.github.astroryan.commerce.observe;

import io.github.astroryan.commerce.StoreRef;

/** The outcome of a token refresh for one store. It never carries a token. */
public record TokenEvent(StoreRef store, Outcome outcome) {

    public enum Outcome {
        REFRESHED,
        /** The platform rejected the refresh: the merchant must authorize the app again. */
        REAUTHORIZATION_REQUIRED
    }
}
