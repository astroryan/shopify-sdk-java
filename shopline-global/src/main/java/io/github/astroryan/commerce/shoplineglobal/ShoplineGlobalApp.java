package io.github.astroryan.commerce.shoplineglobal;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The credentials of one SHOPLINE global app, from the Partner Portal (Apps, the app, "App credentials").
 * The app secret signs the token calls and verifies what SHOPLINE sends: the install request, the
 * authorization callback and webhooks.
 */
public final class ShoplineGlobalApp {

    private final String appKey;
    private final String appSecret;
    private final Set<String> scopes;
    private final String redirectUri;

    private ShoplineGlobalApp(Builder builder) {
        this.appKey = requireText(builder.appKey, "appKey");
        this.appSecret = requireText(builder.appSecret, "appSecret");
        // In the order given: it is the order of the authorization URL
        this.scopes = Collections.unmodifiableSet(new LinkedHashSet<>(builder.scopes));
        this.redirectUri = builder.redirectUri;
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return value;
    }

    public static Builder builder() {
        return new Builder();
    }

    public String appKey() {
        return appKey;
    }

    public String appSecret() {
        return appSecret;
    }

    /** The access scopes the app asks for, such as {@code read_products}. */
    public Set<String> scopes() {
        return scopes;
    }

    /** One of the app's callback URLs; null for an app that never starts an authorization. */
    public String redirectUri() {
        return redirectUri;
    }

    /** Never prints the secret. */
    @Override
    public String toString() {
        return "ShoplineGlobalApp[appKey=" + appKey + ", scopes=" + scopes + ", redirectUri=" + redirectUri + "]";
    }

    public static final class Builder {

        private String appKey;
        private String appSecret;
        private final Set<String> scopes = new LinkedHashSet<>();
        private String redirectUri;

        private Builder() {
        }

        public Builder appKey(String appKey) {
            this.appKey = appKey;
            return this;
        }

        public Builder appSecret(String appSecret) {
            this.appSecret = appSecret;
            return this;
        }

        public Builder scopes(String... scopes) {
            this.scopes.addAll(List.of(scopes));
            return this;
        }

        /** Needed for {@code auth().authorizationUrl(..)}: the URL SHOPLINE sends the merchant back to. */
        public Builder redirectUri(String redirectUri) {
            this.redirectUri = Objects.requireNonNull(redirectUri, "redirectUri");
            return this;
        }

        public ShoplineGlobalApp build() {
            return new ShoplineGlobalApp(this);
        }
    }
}
