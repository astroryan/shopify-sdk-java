package io.github.astroryan.commerce.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;

/**
 * The tokens of one store.
 *
 * @param accessExpiresAt  null when the access token does not expire
 * @param refreshToken     null when the platform gives none
 * @param refreshExpiresAt null when there is no refresh token or it does not expire
 */
public record StoreToken(String accessToken, Instant accessExpiresAt,
                         String refreshToken, Instant refreshExpiresAt,
                         Set<String> scopes) {

    public StoreToken {
        Objects.requireNonNull(accessToken, "accessToken");
        scopes = scopes != null ? Set.copyOf(scopes) : Set.of();
    }

    /** A token that does not expire and cannot be refreshed. */
    public static StoreToken nonExpiring(String accessToken) {
        return new StoreToken(accessToken, null, null, null, Set.of());
    }

    /** Whether the access token has expired at {@code now}, or will within {@code ahead} of it. */
    public boolean expiresWithin(Duration ahead, Instant now) {
        return accessExpiresAt != null && !now.plus(ahead).isBefore(accessExpiresAt);
    }

    /** Never prints a token. */
    @Override
    public String toString() {
        return "StoreToken[accessExpiresAt=" + accessExpiresAt + ", refreshToken="
            + (refreshToken != null ? "present" : "none") + ", refreshExpiresAt=" + refreshExpiresAt
            + ", scopes=" + scopes + "]";
    }
}
