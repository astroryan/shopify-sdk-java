package io.github.astroryan.commerce.observe;

import io.github.astroryan.commerce.StoreRef;

/** The outcome of a token refresh for one store. It never carries a token. */
public record TokenEvent(StoreRef store, Outcome outcome) {

    public enum Outcome {
        /** The platform issued a new token and the token store holds it. */
        REFRESHED,
        /** The platform rejected the refresh: the merchant must authorize the app again. */
        REAUTHORIZATION_REQUIRED,
        /**
         * The platform issued a new token and the token store failed to save it. On a platform that
         * rotates refresh tokens the stored pair is now unusable.
         */
        NOT_SAVED
    }
}
