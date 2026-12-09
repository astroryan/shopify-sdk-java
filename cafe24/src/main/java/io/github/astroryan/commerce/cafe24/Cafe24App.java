package io.github.astroryan.commerce.cafe24;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * The credentials of one Cafe24 app, from the Cafe24 Developer Center. One app serves every mall
 * that installed it.
 *
 * @param scopes      the Admin scopes the app asks for, without the {@code mall.} prefix:
 *                    {@code read_product}, {@code write_order}
 * @param redirectUri the callback URL registered for the app; null when the application never runs
 *                    the authorization flow itself
 * @param webhookKey  the webhook verification key; null when the application receives no webhooks.
 *                    A blank key is refused
 * @param frontApiKey the Front API key; null to call the Front API with the client ID alone, which
 *                    Cafe24 counts as unauthenticated and limits more strictly
 * @param ordersSince a moment before which no mall of this app has an order, such as the day the
 *                    oldest mall opened; null when it is not known. An order list without
 *                    {@code createdAfter} goes back to it: Cafe24 searches orders in ranges of three
 *                    months, each counted with one request, and without this moment the unified list
 *                    counts back to 2003 (about 96 requests after the oldest order)
 */
public record Cafe24App(String clientId, String clientSecret, List<String> scopes, String redirectUri,
                        String webhookKey, String frontApiKey, Instant ordersSince) {

    public Cafe24App {
        Objects.requireNonNull(clientId, "clientId");
        Objects.requireNonNull(clientSecret, "clientSecret");
        scopes = scopes != null ? List.copyOf(scopes) : List.of();
        // An empty key would be "matched" by a delivery with an empty X-API-Key header
        if (webhookKey != null && webhookKey.isBlank()) {
            throw new IllegalArgumentException("The Cafe24 webhook key is blank. Give the app's webhook verification "
                + "key, or none (null) when the application receives no webhooks");
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Never prints a secret or a key. */
    @Override
    public String toString() {
        return "Cafe24App[clientId=" + clientId + ", scopes=" + scopes + "]";
    }

    public static final class Builder {

        private String clientId;
        private String clientSecret;
        private List<String> scopes;
        private String redirectUri;
        private String webhookKey;
        private String frontApiKey;
        private Instant ordersSince;

        private Builder() {
        }

        /** A moment before which no mall of this app has an order: an unfiltered order list stops there. */
        public Builder ordersSince(Instant ordersSince) {
            this.ordersSince = ordersSince;
            return this;
        }

        public Builder clientId(String clientId) {
            this.clientId = clientId;
            return this;
        }

        public Builder clientSecret(String clientSecret) {
            this.clientSecret = clientSecret;
            return this;
        }

        public Builder scopes(String... scopes) {
            this.scopes = List.of(scopes);
            return this;
        }

        public Builder redirectUri(String redirectUri) {
            this.redirectUri = redirectUri;
            return this;
        }

        public Builder webhookKey(String webhookKey) {
            this.webhookKey = webhookKey;
            return this;
        }

        public Builder frontApiKey(String frontApiKey) {
            this.frontApiKey = frontApiKey;
            return this;
        }

        public Cafe24App build() {
            return new Cafe24App(clientId, clientSecret, scopes, redirectUri, webhookKey, frontApiKey, ordersSince);
        }
    }
}
