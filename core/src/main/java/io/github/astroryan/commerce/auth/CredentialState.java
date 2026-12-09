package io.github.astroryan.commerce.auth;

import java.time.Instant;

/**
 * What a {@link TokenStore} holds for one store: its token, and the <b>event mark</b> that orders
 * the credential events a platform dates (SHOPLINE Asia's installation tokens arrive by webhook,
 * and webhooks arrive in any order and more than once).
 *
 * The mark is the two last components. It is kept when the token is deleted: a revocation leaves it
 * behind, so that an older event that is delivered again does not bring the credential back.
 *
 * @param token              the store's token; null when none is stored
 * @param lastEventAt        the time the platform gave the last dated event that was accepted; null
 *                           when none was
 * @param revokedTokenDigest a digest of the token the last accepted revocation named (never the
 *                           token itself); null when there was none
 */
public record CredentialState(StoreToken token, Instant lastEventAt, String revokedTokenDigest) {

    /** A store nothing is known of. */
    public static final CredentialState EMPTY = new CredentialState(null, null, null);

    /** Never prints a token. */
    @Override
    public String toString() {
        return "CredentialState[token=" + (token != null ? "present" : "none") + ", lastEventAt=" + lastEventAt
            + ", revokedTokenDigest=" + (revokedTokenDigest != null ? "present" : "none") + "]";
    }
}
