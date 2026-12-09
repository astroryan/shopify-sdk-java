package io.github.astroryan.commerce.shopify;

import java.net.URI;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The credentials of one Shopify app.
 *
 * @param scopes            the access scopes the app asks for in the authorization code flow
 * @param redirectUri       where Shopify sends the merchant back in the authorization code flow; null
 *                          for an app that never uses that flow
 * @param clientCredentials whether the app and its stores belong to one organisation, so that a token
 *                          is obtained and renewed with the client credentials grant
 */
public record ShopifyApp(String clientId, String clientSecret, Set<String> scopes, URI redirectUri,
                         boolean clientCredentials) {

    public ShopifyApp {
        Objects.requireNonNull(clientId, "clientId");
        Objects.requireNonNull(clientSecret, "clientSecret");
        // in the order given, which is the order of the authorization URL
        scopes = scopes != null ? Collections.unmodifiableSet(new LinkedHashSet<>(scopes)) : Set.of();
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Never prints the secret. */
    @Override
    public String toString() {
        return "ShopifyApp[clientId=" + clientId + "]";
    }

    public static final class Builder {

        private String clientId;
        private String clientSecret;
        private final Set<String> scopes = new LinkedHashSet<>();
        private URI redirectUri;
        private boolean clientCredentials;

        private Builder() {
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
            this.scopes.addAll(List.of(scopes));
            return this;
        }

        public Builder redirectUri(URI redirectUri) {
            this.redirectUri = redirectUri;
            return this;
        }

        public Builder clientCredentials(boolean clientCredentials) {
            this.clientCredentials = clientCredentials;
            return this;
        }

        public ShopifyApp build() {
            return new ShopifyApp(clientId, clientSecret, scopes, redirectUri, clientCredentials);
        }
    }
}
