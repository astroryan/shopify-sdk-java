package io.github.astroryan.commerce.shopify.http;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;

import java.net.URI;
import java.util.regex.Pattern;

/**
 * Where the APIs of a store are. The store ID is the shop domain, {@code acme.myshopify.com}; any
 * other value is refused, so that a store ID taken from a request can never send the app's
 * credentials to another host.
 */
public final class ShopifyUrls {

    /** The API version of this release: the generated clients are built from the schema of this version. */
    public static final String API_VERSION = "2026-10";

    // The pattern Shopify documents for validating the shop parameter
    private static final Pattern SHOP_DOMAIN = Pattern.compile("^[a-zA-Z0-9][a-zA-Z0-9\\-]*\\.myshopify\\.com$");

    private final String baseUrl;

    /**
     * @param baseUrl null for Shopify itself; otherwise every request of every store goes to this
     *                URL plus the path Shopify documents after the host (a mock server in tests)
     */
    public ShopifyUrls(String baseUrl) {
        this.baseUrl = baseUrl == null ? null : baseUrl.replaceAll("/+$", "");
    }

    /** {@code https://acme.myshopify.com}, or the base URL given instead. */
    public String origin(StoreRef store) {
        if (store.platform() != Platform.SHOPIFY) {
            throw new IllegalArgumentException(store + " is not a Shopify store");
        }
        if (!SHOP_DOMAIN.matcher(store.storeId()).matches()) {
            throw new IllegalArgumentException("A Shopify store ID is the shop domain, for example acme.myshopify.com; got "
                + store.storeId());
        }
        return baseUrl != null ? baseUrl : "https://" + store.storeId();
    }

    public URI adminGraphQl(StoreRef store) {
        return URI.create(adminRest(store) + "/graphql.json");
    }

    /** The URL that REST paths such as {@code /orders.json} are appended to. */
    public String adminRest(StoreRef store) {
        return origin(store) + "/admin/api/" + API_VERSION;
    }

    public URI storefrontGraphQl(StoreRef store) {
        return URI.create(origin(store) + "/api/" + API_VERSION + "/graphql.json");
    }

    public String authorize(StoreRef store) {
        return origin(store) + "/admin/oauth/authorize";
    }

    public URI accessToken(StoreRef store) {
        return URI.create(origin(store) + "/admin/oauth/access_token");
    }
}
